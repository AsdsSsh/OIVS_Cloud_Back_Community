package com.ovis.cloud.pathplanning.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ovis.cloud.pathplanning.model.document.PathPlanDocument;
import com.ovis.cloud.pathplanning.model.document.PathPlanTaskDocument;
import com.ovis.cloud.pathplanning.model.dto.PathPlanReceiveDTO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanDispatchVO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanItemVO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanReceiveVO;
import com.ovis.cloud.pathplanning.repository.PathPlanRepository;
import com.ovis.cloud.pathplanning.repository.PathPlanTaskRepository;
import com.ovis.cloud.pathplanning.service.PathPlanServiceI;
import config.RedisStreamConstants;
import lombok.extern.slf4j.Slf4j;
import model.statics.PageResult;
import model.statics.Result;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 路径规划业务实现。
 * <ol>
 * <li>接收算法侧上报，落库 MongoDB 草稿表 (path_plan_results)</li>
 * <li>分页查询规划结果</li>
 * <li>按 taskId 派发时，锁定草稿、接收前端干预的 metadata、落库下发表 (path_plan_tasks)、最终写入 Redis Stream</li>
 * </ol>
 */
@Slf4j
@Service
public class PathPlanServiceImpl implements PathPlanServiceI {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final PathPlanRepository pathPlanRepository;
    private final PathPlanTaskRepository pathPlanTaskRepository; // 注入下发表 Repository
    private final MongoTemplate mongoTemplate;
    private final StringRedisTemplate streamRedisTemplate;
    private final StringRedisTemplate redisTemplate;

    public PathPlanServiceImpl(PathPlanRepository pathPlanRepository,
                               PathPlanTaskRepository pathPlanTaskRepository,
                               MongoTemplate mongoTemplate,
                               @Qualifier("streamRedisTemplate") StringRedisTemplate streamRedisTemplate,
                               @Qualifier("defaultStringRedisTemplate") StringRedisTemplate redisTemplate) {
        this.pathPlanRepository = pathPlanRepository;
        this.pathPlanTaskRepository = pathPlanTaskRepository;
        this.mongoTemplate = mongoTemplate;
        this.streamRedisTemplate = streamRedisTemplate;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Result<PathPlanReceiveVO> receivePlanResult(PathPlanReceiveDTO dto) {
        long receivedAt = System.currentTimeMillis();

        log.info("[PathPlan] 收到规划结果 taskId={}, tenantId={}", dto.taskId(), dto.tenantId());

        PathPlanDocument doc = PathPlanDocument.builder()
                .taskId(dto.taskId())
                .tenantId(dto.tenantId())
                .algorithmVersion(dto.algorithmVersion())
                .timestamp(dto.timestamp())
                .receivedAt(receivedAt)
                .metadata(dto.metadata())
                .metadataDispatched(Boolean.FALSE)
                .build();
        pathPlanRepository.save(doc);
        log.info("[PathPlan] 已持久化至 MongoDB 草稿表 taskId={}", dto.taskId());

        return new Result<PathPlanReceiveVO>()
                .success(new PathPlanReceiveVO(dto.taskId(), receivedAt));
    }

    @Override
    public Result<PageResult<PathPlanItemVO>> listByTenant(String tenantId, Integer page, Integer size) {
        if (tenantId == null || tenantId.isBlank()) {
            return new Result<PageResult<PathPlanItemVO>>().error("tenantId 不能为空");
        }
        int p = (page == null || page < 1) ? 1 : page;
        int s = (size == null || size < 1 || size > 100) ? 10 : size;

        PageRequest pageable = PageRequest.of(p - 1, s, Sort.by(Sort.Direction.DESC, "receivedAt"));
        Page<PathPlanDocument> result = pathPlanRepository.findByTenantId(tenantId, pageable);

        List<PathPlanItemVO> items = result.getContent().stream()
                .map(this::toItemVO)
                .toList();

        PageResult<PathPlanItemVO> pageResult = PageResult.of(items, result.getTotalElements(), p, s);
        return new Result<PageResult<PathPlanItemVO>>().success(pageResult);
    }

    @Override
    public Result<PathPlanDispatchVO> dispatchMetadata(String tenantId, String taskId, String metadataParam) {
        if (taskId == null || taskId.isBlank() || tenantId == null || tenantId.isBlank()) {
            return new Result<PathPlanDispatchVO>().error("taskId 或 tenantId 不能为空");
        }

        long dispatchedAt = System.currentTimeMillis();

        // 1. 乐观更新/获取草稿表记录，表明该草稿已被派发过
        Query query = new Query(Criteria.where("_id").is(taskId).and("tenantId").is(tenantId));
        Update update = new Update()
                .set("metadataDispatched", Boolean.TRUE)
                .set("metadataDispatchedAt", dispatchedAt);

        FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true);
        PathPlanDocument draftDoc = mongoTemplate.findAndModify(query, update, options, PathPlanDocument.class);
        if (draftDoc == null) {
            return new Result<PathPlanDispatchVO>().error("规划草稿不存在或租户不匹配: taskId=" + taskId);
        }

        // 2. 选定最终执行的 metadata 节点与 Map 结构（优先使用前端干预微调传进来的值；无传则回退草稿默认值）
        ObjectMapper mapper = OBJECT_MAPPER;
        JsonNode metadataNode;

        if (metadataParam != null && !metadataParam.isBlank()) {
            try {
                metadataNode = mapper.readTree(metadataParam);
            } catch (JsonProcessingException e) {
                log.error("[PathPlan] 前端传入的微调 metadata 非法 JSON taskId={}, error={}", taskId, e.getMessage());
                return new Result<PathPlanDispatchVO>().error("metadata 非法 JSON: " + e.getOriginalMessage());
            }
            if (!metadataNode.isObject()) {
                return new Result<PathPlanDispatchVO>().error("metadata 必须是 JSON 对象");
            }
        } else {
            if (draftDoc.getMetadata() == null) {
                return new Result<PathPlanDispatchVO>().error("数据库草稿中 metadata 为空，请显式传入微调后的 metadata");
            }
            metadataNode = mapper.valueToTree(draftDoc.getMetadata());
        }

        // 3. 严格解析 ros_task_payloads 数组：每个元素 = 一个设备的独立规划。
        //    最新协议下，真正用于下发路由的设备 ID 优先取 metadata.robots[*].hardware_id，
        //    并通过 planning_slot_id / original_hardware_id / 数组下标 与 ros_task_payloads[*] 匹配；
        //    旧协议则回退到 metadata.ros_task_payloads[*].robot.hardware_id。
        JsonNode payloadsNode = metadataNode.path("ros_task_payloads");
        if (!payloadsNode.isArray() || payloadsNode.isEmpty()) {
            log.error("[PathPlan] 最终下发的 metadata 缺少 ros_task_payloads 数组，拒绝派发 taskId={}", taskId);
            return new Result<PathPlanDispatchVO>().error("metadata 缺少 ros_task_payloads 配置");
        }

        // 4. 先做一次预校验，确保每个 payload 都能解析出下发目标 deviceId；任一缺失则整体拒绝，避免半下发的脏数据
        int total = payloadsNode.size();
        List<String> deviceIds = new ArrayList<>(total);
        List<String> deviceTaskIds = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            JsonNode p = payloadsNode.get(i);
            String hwId = resolveDispatchDeviceId(metadataNode, p, i);
            if (hwId == null || hwId.isBlank()) {
                log.error("[PathPlan] ros_task_payloads[{}] 无法解析下发 deviceId，拒绝派发 taskId={}", i, taskId);
                return new Result<PathPlanDispatchVO>()
                        .error("ros_task_payloads[" + i + "] 无法解析下发 deviceId，请检查 metadata.robots 或 ros_task_payloads.robot.hardware_id");
            }

            JsonNode robotNode = p.path("robot");
            if (!(p instanceof ObjectNode) || !(robotNode instanceof ObjectNode)) {
                log.error("[PathPlan] ros_task_payloads[{}].robot 不是对象，拒绝派发 taskId={}", i, taskId);
                return new Result<PathPlanDispatchVO>()
                        .error("ros_task_payloads[" + i + "].robot 必须是 JSON 对象");
            }

            ObjectNode robotObjectNode = (ObjectNode) robotNode;
            String payloadRobotHwId = blankToNull(robotObjectNode.path("hardware_id").asText(null));
            if (!hwId.equals(payloadRobotHwId)) {
                robotObjectNode.put("hardware_id", hwId);
                log.info("[PathPlan] 已重写 payload 机器人 hardware_id taskId={}, payloadIndex={}, from={}, to={}",
                        taskId, i, payloadRobotHwId, hwId);
            }

            deviceIds.add(hwId);
            // 设备侧 task_id（如 mp_interactive_plan_xxx_cyberdog2_01），缺失则回退到草稿 taskId
            String devTaskId = p.path("task_id").asText(null);
            if (devTaskId == null || devTaskId.isBlank()) {
                devTaskId = draftDoc.getTaskId();
            }
            deviceTaskIds.add(devTaskId);
        }

        // 5. 逐个设备：落下发快照库 + 写 Redis Stream
        List<PathPlanDispatchVO.DispatchItem> items = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            JsonNode payloadNode = payloadsNode.get(i);
            String deviceId = deviceIds.get(i);
            String deviceTaskId = deviceTaskIds.get(i);

            // 5.1 单设备 metadata 快照：直接使用 ros_task_payloads[i]，不再包最外层 ros_task_payloads
            Map<String, Object> singleMetadataMap;
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> singlePayloadMap = mapper.treeToValue(payloadNode, Map.class);
                singleMetadataMap = singlePayloadMap;
            } catch (JsonProcessingException e) {
                log.error("[PathPlan] ros_task_payloads[{}] 序列化失败 taskId={}, error={}", i, taskId, e.getMessage());
                return new Result<PathPlanDispatchVO>().error("ros_task_payloads[" + i + "] 解析失败");
            }

            // 5.2 持久化下发快照
            String dispatchId = UUID.randomUUID().toString().replace("-", "");
            PathPlanTaskDocument taskDoc = PathPlanTaskDocument.builder()
                    .dispatchId(dispatchId)
                    .taskId(draftDoc.getTaskId())
                    .tenantId(draftDoc.getTenantId())
                    .algorithmVersion(draftDoc.getAlgorithmVersion())
                    .planTimestamp(draftDoc.getTimestamp())
                    .metadata(singleMetadataMap)
                    .dispatchedAt(dispatchedAt)
                    .status(0)
                    .build();
            try {
                pathPlanTaskRepository.save(taskDoc);
                log.info("[PathPlan] 设备级下发快照已落库 dispatchId={}, taskId={}, deviceId={}, payloadIndex={}",
                        dispatchId, taskId, deviceId, i);
            } catch (Exception e) {
                log.error("[PathPlan] 设备级下发快照落库失败 taskId={}, deviceId={}, payloadIndex={}, error={}",
                        taskId, deviceId, i, e.getMessage(), e);
                return new Result<PathPlanDispatchVO>().error("下发任务持久化失败: " + e.getMessage());
            }

            // 5.3 推送到 Redis Stream，message-engine 据此下行到对应设备的 MQTT 主题
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("dispatchId", dispatchId);
            payload.put("deviceId", deviceId);
            payload.put("tenantId", draftDoc.getTenantId());
            payload.put("taskId", deviceTaskId); // 使用设备侧 task_id 作为 MQTT 报文中的 task_id
            payload.put("parentTaskId", draftDoc.getTaskId()); // 同时携带原始草稿 taskId 用于追溯
            payload.put("payloadIndex", i);
            payload.put("timestamp", dispatchedAt);
            payload.put("metadata", singleMetadataMap);

            try {
                Map<String, String> fields = new LinkedHashMap<>();
                // _key 改为 deviceId（与其它设备级下行 Stream 保持一致），并便于按设备路由 / 排查
                fields.put("_key", deviceId);
                fields.put("payload", mapper.writeValueAsString(payload));

                StringRecord record = StreamRecords.string(fields)
                        .withStreamKey(RedisStreamConstants.STREAM_PATH_PLAN_METADATA);
                streamRedisTemplate.opsForStream().add(record);

                log.info("[PathPlan] Redis 投递成功 dispatchId={}, taskId={}, deviceId={}, payloadIndex={}",
                        dispatchId, taskId, deviceId, i);
            } catch (Exception e) {
                log.error("[PathPlan] Redis Stream 投递失败 dispatchId={}, taskId={}, deviceId={}, error={}",
                        dispatchId, taskId, deviceId, e.getMessage(), e);
                return new Result<PathPlanDispatchVO>().error("Redis Stream 写入失败: " + e.getMessage());
            }

            items.add(new PathPlanDispatchVO.DispatchItem(dispatchId, deviceId, deviceTaskId, i));
        }

        return new Result<PathPlanDispatchVO>()
                .success(new PathPlanDispatchVO(taskId, dispatchedAt, items.size(), items));
    }

    /**
     * 解析用于 Redis Stream / MQTT 路由的目标设备 ID。
     * <p>
     * 最新 metadata 中，顶层 {@code robots[*].hardware_id} 表示实际下发设备 ID，
     * {@code ros_task_payloads[*].robot.hardware_id} 可能仍保留算法侧/原始设备 ID。
     * 因此优先按 planning_slot_id、original_hardware_id、数组下标在顶层 robots 中匹配；
     * 若顶层 robots 不存在或无法匹配，则回退到旧协议字段 {@code ros_task_payloads[*].robot.hardware_id}。
     */
    private String resolveDispatchDeviceId(JsonNode metadataNode, JsonNode payloadNode, int payloadIndex) {
        JsonNode payloadRobotNode = payloadNode.path("robot");
        String payloadSlotId = blankToNull(payloadRobotNode.path("planning_slot_id").asText(null));
        String payloadHardwareId = blankToNull(payloadRobotNode.path("hardware_id").asText(null));

        JsonNode robotsNode = metadataNode.path("robots");
        if (robotsNode.isArray() && !robotsNode.isEmpty()) {
            String bySlotId = findRobotHardwareId(robotsNode, "planning_slot_id", payloadSlotId);
            if (bySlotId != null) {
                return bySlotId;
            }

            String byOriginalHardwareId = findRobotHardwareId(robotsNode, "original_hardware_id", payloadHardwareId);
            if (byOriginalHardwareId != null) {
                return byOriginalHardwareId;
            }

            if (payloadIndex >= 0 && payloadIndex < robotsNode.size()) {
                String byIndex = blankToNull(robotsNode.get(payloadIndex).path("hardware_id").asText(null));
                if (byIndex != null) {
                    return byIndex;
                }
            }
        }

        return payloadHardwareId;
    }

    private String findRobotHardwareId(JsonNode robotsNode, String matchField, String matchValue) {
        if (matchValue == null) {
            return null;
        }
        for (JsonNode robotNode : robotsNode) {
            String candidate = blankToNull(robotNode.path(matchField).asText(null));
            if (matchValue.equals(candidate)) {
                return blankToNull(robotNode.path("hardware_id").asText(null));
            }
        }
        return null;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    @Override
    public Result<String> getState(String deviceId) {
        log.info("[PathPlan] 开始查询设备状态 deviceId={}", deviceId);
        Object data = redisTemplate.opsForHash().get("deviceState", deviceId);
        if (Objects.isNull(data)) {
            log.warn("[PathPlan] 未查询到设备状态 deviceId={}", deviceId);
            return new Result<String>().error("未查询到设备状态: deviceId=" + deviceId);
        }

        log.info("[PathPlan] 查询设备状态成功 deviceId={}", deviceId);
        return new Result<String>().success(data.toString());
    }

    @Override
    public Result<Boolean> deletePlanResult(String tenantId, String taskId) {
        log.info("[PathPlan] 开始执行删除操作 tenantId={}, taskId={}", tenantId, taskId);
        Query query = new Query(Criteria.where("_id").is(taskId).and("tenantId").is(tenantId));

        try {
            var deleteResult = mongoTemplate.remove(query, PathPlanDocument.class);
            if (deleteResult.getDeletedCount() == 0) {
                log.warn("[PathPlan] 删除失败，记录不存在或租户不匹配 tenantId={}, taskId={}", tenantId, taskId);
                return new Result<Boolean>().error("未找到相关规划记录，或您无权删除该记录");
            }
            log.info("[PathPlan] 删除成功 tenantId={}, taskId={}", tenantId, taskId);
            return new Result<Boolean>().success(Boolean.TRUE);
        } catch (Exception e) {
            log.error("[PathPlan] 删除异常 tenantId={}, taskId={}, error={}", tenantId, taskId, e.getMessage(), e);
            return new Result<Boolean>().error("数据库操作失败: " + e.getMessage());
        }
    }

    private PathPlanItemVO toItemVO(PathPlanDocument d) {
        return new PathPlanItemVO(
                d.getTaskId(),
                d.getTenantId(),
                d.getAlgorithmVersion(),
                d.getTimestamp(),
                d.getReceivedAt(),
                Boolean.TRUE.equals(d.getMetadataDispatched()),
                d.getMetadataDispatchedAt(),
                d.getMetadata()
        );
    }


    @Override
    public Result<PageResult<PathPlanTaskDocument>> listTasksByTenant(String tenantId, Integer page, Integer size) {
        if (tenantId == null || tenantId.isBlank()) {
            return new Result<PageResult<PathPlanTaskDocument>>().error("tenantId 不能为空");
        }
        int p = (page == null || page < 1) ? 1 : page;
        int s = (size == null || size < 1 || size > 100) ? 10 : size;

        // 正式任务按真正的下发时间 (dispatchedAt) 倒序排列
        PageRequest pageable = PageRequest.of(p - 1, s, Sort.by(Sort.Direction.DESC, "dispatchedAt"));
        Page<PathPlanTaskDocument> result = pathPlanTaskRepository.findByTenantId(tenantId, pageable);

        PageResult<PathPlanTaskDocument> pageResult = PageResult.of(result.getContent(), result.getTotalElements(), p, s);
        return new Result<PageResult<PathPlanTaskDocument>>().success(pageResult);
    }

    @Override
    public Result<Boolean> deleteTaskResult(String tenantId, String dispatchId) {
        log.info("[PathPlan] 开始执行正式下发记录删除 tenantId={}, dispatchId={}", tenantId, dispatchId);
        // 注意：此处查询和删除匹配的是主键 _id 也就是 dispatchId
        Query query = new Query(Criteria.where("_id").is(dispatchId).and("tenantId").is(tenantId));

        try {
            var deleteResult = mongoTemplate.remove(query, PathPlanTaskDocument.class);
            if (deleteResult.getDeletedCount() == 0) {
                log.warn("[PathPlan] 删除正式任务失败，记录不存在或租户不匹配 tenantId={}, dispatchId={}", tenantId, dispatchId);
                return new Result<Boolean>().error("未找到相关下发记录，或您无权删除该记录");
            }
            log.info("[PathPlan] 删除正式下发记录成功 tenantId={}, dispatchId={}", tenantId, dispatchId);
            return new Result<Boolean>().success(Boolean.TRUE);
        } catch (Exception e) {
            log.error("[PathPlan] 删除正式下发记录异常 tenantId={}, dispatchId={}, error={}", tenantId, dispatchId, e.getMessage(), e);
            return new Result<Boolean>().error("数据库操作失败: " + e.getMessage());
        }
    }
}