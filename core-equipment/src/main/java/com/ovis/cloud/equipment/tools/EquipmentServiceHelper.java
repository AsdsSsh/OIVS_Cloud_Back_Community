package com.ovis.cloud.equipment.tools;

import com.ovis.cloud.equipment.grpc.UserGrpcClient;
import com.ovis.cloud.equipment.mapper.EquipmentInstanceMapper;
import com.ovis.cloud.equipment.mapper.EquipmentTemplateMapper;
import com.ovis.cloud.equipment.model.dao.EquipmentInstanceDAO;
import com.ovis.cloud.equipment.model.dao.EquipmentTemplateDAO;
import com.ovis.cloud.equipment.model.enums.EquipmentDbEnum;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceStatsVO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceVO;
import com.ovis.cloud.equipment.model.vo.EquipmentTemplateVO;
import com.ovis.cloud.equipment.service.device.DeviceOnlineService;
import model.statics.PageResult;
import model.statics.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 装备服务公共查询助手
 * 提取自 EquipmentTemplateServiceE / EquipmentInstanceServiceE 的私有方法，
 * 统一管理分页查询、统计、模板名称解析等可复用逻辑
 */
@Slf4j
@Component
public class EquipmentServiceHelper {

    private final EquipmentInstanceMapper instanceMapper;
    private final EquipmentTemplateMapper templateMapper;
    private final UserGrpcClient userGrpcClient;
    private final DeviceOnlineService deviceOnlineService;

    /** 表名常量 */
    private static final String INST = EquipmentDbEnum.INSTANCE_TABLE.getValue();
    private static final String TPL  = EquipmentDbEnum.TEMPLATE_TABLE.getValue();

    public EquipmentServiceHelper(EquipmentInstanceMapper instanceMapper,
                                  EquipmentTemplateMapper templateMapper,
                                  UserGrpcClient userGrpcClient,
                                  DeviceOnlineService deviceOnlineService) {
        this.instanceMapper = instanceMapper;
        this.templateMapper = templateMapper;
        this.userGrpcClient = userGrpcClient;
        this.deviceOnlineService = deviceOnlineService;
    }

    // ==================== 通用 ====================

    /**
     * 解析模板名称
     */
    public String resolveTemplateName(String templateId, String schema) {
        if (templateId == null || templateId.isBlank()) return null;
        EquipmentTemplateDAO tpl = templateMapper.getById(templateId, schema, TPL);
        return tpl != null ? tpl.getName() : null;
    }

    /**
     * 综合 Redis 在线状态 + 告警/错误状态，解析设备完整状态
     * 优先级：error > warning > online > offline
     *
     * @param online      是否在线（来自 batchIsOnline）
     * @param alertStatus 告警状态（来自 batchGetDeviceStatus），可为 null
     * @return 完整状态字符串
     */
    private String resolveStatus(Boolean online, String alertStatus) {
        if ("error".equals(alertStatus)) return "error";
        if ("warning".equals(alertStatus)) return "warning";
        return Boolean.TRUE.equals(online) ? "online" : "offline";
    }

    // ==================== 模板查询 ====================

    /**
     * 将 DAO 转为 VO 并填充设备统计数量
     * online/offline/warning/error 全部从 Redis 判断
     */
    public EquipmentTemplateVO toTemplateVOWithCounts(EquipmentTemplateDAO dao, String schema) {
        Long deviceCount  = instanceMapper.countByTemplateId(dao.getId(), schema, INST);

        // 从 Redis 批量查在线状态 & 告警状态（以实例 id 作为 deviceId）
        List<String> deviceIds = instanceMapper.listDeviceIdsByTemplateId(dao.getId(), schema, INST);
        Map<String, Boolean> onlineMap = deviceOnlineService.batchIsOnline(deviceIds);
        Map<String, String> statusMap = deviceOnlineService.batchGetDeviceStatus(deviceIds);

        long onlineCount  = onlineMap.values().stream().filter(Boolean::booleanValue).count();
        long offlineCount = deviceCount - onlineCount;
        long warningCount = statusMap.values().stream().filter("warning"::equals).count();

        return EquipmentConvertHelper.toTemplateVO(dao, deviceCount, onlineCount, offlineCount, warningCount);
    }

    /**
     * 主账号查询：自己 + 所有子账号的模板数据
     */
    public Result<PageResult<EquipmentTemplateVO>> queryTemplatesByMainAccount(String mainUserId, int offset, int size, int page, String schema) {
        List<String> subIds = userGrpcClient.getSubUserIdsByUserId(mainUserId).getUserIdsList();
        List<String> allTenantIds = new java.util.ArrayList<>(subIds);
        allTenantIds.add(mainUserId);

        List<EquipmentTemplateDAO> records = templateMapper.listByTenantIds(allTenantIds, offset, size, schema, TPL);
        Long total = templateMapper.countByTenantIds(allTenantIds, schema, TPL);
        List<EquipmentTemplateVO> voList = records.stream()
                .map(dao -> toTemplateVOWithCounts(dao, schema))
                .toList();
        return new Result<PageResult<EquipmentTemplateVO>>().success(PageResult.of(voList, total, page, size));
    }

    /**
     * 单租户模板查询
     */
    public Result<PageResult<EquipmentTemplateVO>> queryTemplatesSingleTenant(String tenantId, int offset, int size, int page, String schema) {
        List<EquipmentTemplateDAO> records = templateMapper.listByTenantId(tenantId, offset, size, schema, TPL);
        Long total = templateMapper.countByTenantId(tenantId, schema, TPL);
        List<EquipmentTemplateVO> voList = records.stream()
                .map(dao -> toTemplateVOWithCounts(dao, schema))
                .toList();
        return new Result<PageResult<EquipmentTemplateVO>>().success(PageResult.of(voList, total, page, size));
    }

    // ==================== 实例查询 ====================

    /**
     * 主账号查询：自己 + 所有子账号的实例数据
     */
    public Result<PageResult<EquipmentInstanceVO>> queryInstancesByMainAccount(String mainUserId, int offset, int size, int page, String schema) {
        List<String> subIds = userGrpcClient.getSubUserIdsByUserId(mainUserId).getUserIdsList();
        List<String> allTenantIds = new java.util.ArrayList<>(subIds);
        allTenantIds.add(mainUserId);

        List<EquipmentInstanceDAO> records = instanceMapper.listByTenantIds(allTenantIds, offset, size, schema, INST);
        Long total = instanceMapper.countByTenantIds(allTenantIds, schema, INST);

        // 批量查 Redis：在线状态 + 告警/错误状态 + 摄像头通道（以实例 id 作为 deviceId）
        List<String> deviceIds = records.stream().map(EquipmentInstanceDAO::getId).toList();
        Map<String, Boolean> onlineMap = deviceOnlineService.batchIsOnline(deviceIds);
        Map<String, String> statusMap = deviceOnlineService.batchGetDeviceStatus(deviceIds);
        Map<String, List<String>> cameraMap = deviceOnlineService.batchGetCameraChannels(deviceIds);

        List<EquipmentInstanceVO> voList = records.stream()
                .map(dao -> {
                    EquipmentInstanceVO vo = EquipmentConvertHelper.toInstanceVO(dao, resolveTemplateName(dao.getTemplateId(), schema));
                    vo.setOnline(onlineMap.getOrDefault(dao.getId(), false));
                    vo.setStatus(resolveStatus(onlineMap.get(dao.getId()), statusMap.get(dao.getId())));
                    vo.setMediaCameraChannels(cameraMap.getOrDefault(dao.getId(), List.of()));
                    return vo;
                })
                .toList();
        return new Result<PageResult<EquipmentInstanceVO>>().success(PageResult.of(voList, total, page, size));
    }

    /**
     * 单租户实例查询
     */
    public Result<PageResult<EquipmentInstanceVO>> queryInstancesSingleTenant(String tenantId, int offset, int size, int page, String schema) {
        List<EquipmentInstanceDAO> records = instanceMapper.listByTenantId(tenantId, offset, size, schema, INST);
        Long total = instanceMapper.countByTenantId(tenantId, schema, INST);

        // 批量查 Redis：在线状态 + 告警/错误状态 + 摄像头通道（以实例 id 作为 deviceId）
        List<String> deviceIds = records.stream().map(EquipmentInstanceDAO::getId).toList();
        log.info("[EquipmentServiceHelper] 查询单租户实例: tenantId={}, schema={}, DB查出的deviceIds={}", tenantId, schema, deviceIds);
        Map<String, Boolean> onlineMap = deviceOnlineService.batchIsOnline(deviceIds);
        log.info("[EquipmentServiceHelper] Redis 在线状态查询结果: onlineMap={}", onlineMap);
        Map<String, String> statusMap = deviceOnlineService.batchGetDeviceStatus(deviceIds);
        Map<String, List<String>> cameraMap = deviceOnlineService.batchGetCameraChannels(deviceIds);

        List<EquipmentInstanceVO> voList = records.stream()
                .map(dao -> {
                    EquipmentInstanceVO vo = EquipmentConvertHelper.toInstanceVO(dao, resolveTemplateName(dao.getTemplateId(), schema));
                    vo.setOnline(onlineMap.getOrDefault(dao.getId(), false));
                    vo.setStatus(resolveStatus(onlineMap.get(dao.getId()), statusMap.get(dao.getId())));
                    vo.setMediaCameraChannels(cameraMap.getOrDefault(dao.getId(), List.of()));
                    return vo;
                })
                .toList();
        return new Result<PageResult<EquipmentInstanceVO>>().success(PageResult.of(voList, total, page, size));
    }

    // ==================== 实例统计 ====================

    /**
     * 主账号统计：自己 + 所有子账号的设备统计
     * online/offline/warning/error 全部从 Redis 判断
     */
    public Result<EquipmentInstanceStatsVO> buildStatsForMainAccount(String mainUserId, String schema) {
        List<String> subIds = userGrpcClient.getSubUserIdsByUserId(mainUserId).getUserIdsList();
        List<String> allTenantIds = new java.util.ArrayList<>(subIds);
        allTenantIds.add(mainUserId);

        Long total = instanceMapper.countByTenantIds(allTenantIds, schema, INST);

        // 从 Redis 批量查在线状态 & 告警/错误状态（以实例 id 作为 deviceId）
        List<String> allDeviceIds = instanceMapper.listDeviceIdsByTenantIds(allTenantIds, schema, INST);
        Map<String, Boolean> onlineMap = deviceOnlineService.batchIsOnline(allDeviceIds);
        Map<String, String> statusMap = deviceOnlineService.batchGetDeviceStatus(allDeviceIds);

        long online  = onlineMap.values().stream().filter(Boolean::booleanValue).count();
        long offline = total - online;
        long warning = statusMap.values().stream().filter("warning"::equals).count();
        long error   = statusMap.values().stream().filter("error"::equals).count();

        EquipmentInstanceStatsVO stats = EquipmentInstanceStatsVO.builder()
                .total(total)
                .online(online)
                .offline(offline)
                .warning(warning)
                .error(error)
                .todayAdded(instanceMapper.countTodayAddedByTenantIds(allTenantIds, schema, INST))
                .build();
        return new Result<EquipmentInstanceStatsVO>().success(stats);
    }

    /**
     * 单租户统计
     * online/offline/warning/error 全部从 Redis 判断
     */
    public Result<EquipmentInstanceStatsVO> buildStatsForSingleTenant(String tenantId, String schema) {
        Long total = instanceMapper.countByTenantId(tenantId, schema, INST);

        // 从 Redis 批量查在线状态 & 告警/错误状态（以实例 id 作为 deviceId）
        List<String> allDeviceIds = instanceMapper.listDeviceIdsByTenantId(tenantId, schema, INST);
        Map<String, Boolean> onlineMap = deviceOnlineService.batchIsOnline(allDeviceIds);
        Map<String, String> statusMap = deviceOnlineService.batchGetDeviceStatus(allDeviceIds);

        long online  = onlineMap.values().stream().filter(Boolean::booleanValue).count();
        long offline = total - online;
        long warning = statusMap.values().stream().filter("warning"::equals).count();
        long error   = statusMap.values().stream().filter("error"::equals).count();

        EquipmentInstanceStatsVO stats = EquipmentInstanceStatsVO.builder()
                .total(total)
                .online(online)
                .offline(offline)
                .warning(warning)
                .error(error)
                .todayAdded(instanceMapper.countTodayAddedByTenantId(tenantId, schema, INST))
                .build();
        return new Result<EquipmentInstanceStatsVO>().success(stats);
    }
}

