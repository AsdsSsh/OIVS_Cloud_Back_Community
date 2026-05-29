package com.ovis.cloud.pathplanning.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.ovis.cloud.pathplanning.model.document.PathPlanTaskDocument;
import com.ovis.cloud.pathplanning.model.dto.PathPlanDispatchDTO;
import com.ovis.cloud.pathplanning.model.dto.PathPlanReceiveDTO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanDispatchVO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanItemVO;
import com.ovis.cloud.pathplanning.model.vo.PathPlanReceiveVO;
import com.ovis.cloud.pathplanning.service.PathPlanServiceI;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import model.constants.GlobalMessageEnum;
import model.statics.PageResult;
import model.statics.Result;
import org.springframework.web.bind.annotation.*;

/**
 * 路径规划 HTTP 入口。
 * <p>
 * 端口由 {@code application.yml} 中 {@code server.port=8087} 指定。
 * <p>
 * 通过 network-gateway 暴露的两个用户侧接口：
 * <ul>
 *   <li>GET  /path-planning/plan/list — 分页查询规划结果</li>
 *   <li>POST /path-planning/plan/{taskId}/dispatch-metadata — 一次性派发 metadata</li>
 * </ul>
 */
@Tag(name = "路径规划", description = "路径规划结果接收与派发接口")
@Slf4j
@RestController
@RequestMapping("/path-planning/plan")
public class PathPlanController {

    private final PathPlanServiceI pathPlanService;

    public PathPlanController(PathPlanServiceI pathPlanService) {
        this.pathPlanService = pathPlanService;
    }

    @Operation(
            summary = "上报路径规划结果",
            description = "算法侧将单次路径规划结果以 JSON 形式 POST 到本接口；",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(schema = @Schema(implementation = PathPlanReceiveDTO.class))
            ),
            responses = {
                    @ApiResponse(responseCode = "200", description = "受理成功，返回 taskId 与受理时间戳"),
                    @ApiResponse(responseCode = "400", description = "参数缺失（taskId / tenantId 为必填）")
            }
    )
    @PostMapping("/result")
    public Result<PathPlanReceiveVO> receivePlanResult(@RequestBody PathPlanReceiveDTO dto) {
        if (dto == null
                || dto.taskId() == null || dto.taskId().isBlank()
                || dto.tenantId() == null || dto.tenantId().isBlank()) {
            return new Result<PathPlanReceiveVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return pathPlanService.receivePlanResult(dto);
    }




    @Operation(summary = "分页查询路径规划结果",
            description = "按租户分页查询路径规划结果，按受理时间倒序。" +
                    "注意: 该接口要通过网关访问，否则要在请求头中带上 X-User-Id : <tenantId> 否则会报400错误。",
            responses = {
                    @ApiResponse(responseCode = "200", description = "查询成功"),
                    @ApiResponse(responseCode = "400", description = "未通过网关访问 / 无X-User-Id 请求头")
            })
    @GetMapping("/list")
    public Result<PageResult<PathPlanItemVO>> list(
            @Parameter(description = "租户 ID（请求头优先）", hidden = true)
            @RequestHeader("X-User-Id") String tenantIdHeader,
            @Parameter(description = "租户 ID")
            @RequestParam(value = "tenantId", required = true) String tenantIdParam,
            @Parameter(description = "页码，从 1 开始")
            @RequestParam(defaultValue = "1") Integer page,
            @Parameter(description = "每页大小，最大 100")
            @RequestParam(defaultValue = "10") Integer size) {
        String tenantId = (tenantIdHeader != null && !tenantIdHeader.isBlank())
                ? tenantIdHeader : tenantIdParam;
        if (tenantId == null || tenantId.isBlank()) {
            return new Result<PageResult<PathPlanItemVO>>()
                    .error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return pathPlanService.listByTenant(tenantId, page, size);
    }




    @Operation(summary = "派发规划 metadata 到 message-engine",
            description = "按 taskId 将 metadata 写入 Redis Stream。" +
                    "tenantId 必传（请求头 X-User-Id 优先，其次 query 参数 tenantId）。" +
                    "请求体中可选传入 metadata 覆盖数据库中已落库的内容；未传或为空时使用数据库默认值。" +
                    "传入 metadata 必须是合法 JSON 对象，且需包含非空的 ros_task_payloads 数组，" +
                    "其中每个元素的 robot.hardware_id 用于路由到对应设备；" +
                    "服务会为数组中的每个元素分别落一条下发快照、写一条 Redis Stream 消息。",
            responses = {
                    @ApiResponse(responseCode = "200", description = "派发成功"),
                    @ApiResponse(responseCode = "400", description = "参数缺失 / 记录不存在 / metadata 非法 / Redis 写入失败")
            }
    )
    @PostMapping("/{taskId}/dispatch-metadata")
    public Result<PathPlanDispatchVO> dispatchMetadata(
            @Parameter(description = "规划任务 ID") @PathVariable String taskId,
            @Parameter(description = "网关token解析透传到该服务的租户ID", hidden = true)
            @RequestHeader(value = "X-User-Id", required = false) String tenantIdHeader,
            @Parameter(description = "租户 ID（必传）")
            @RequestParam(value = "tenantId", required = true) String tenantIdParam,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = false,
                    description = "可选请求体；可携带 metadata 覆盖数据库默认值",
                    content = @Content(schema = @Schema(implementation = PathPlanDispatchDTO.class))
            )
            @RequestBody(required = false) PathPlanDispatchDTO body) {
        String tenantId = (tenantIdHeader != null && !tenantIdHeader.isBlank())
                ? tenantIdHeader : tenantIdParam;
        if (tenantId == null || tenantId.isBlank() || taskId == null || taskId.isBlank()) {
            return new Result<PathPlanDispatchVO>()
                    .error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }

        // 仅当请求体携带了非空 JSON 对象时，才作为 override 传入；否则交由 service 走数据库回退
        String metadataJson = null;
        if (body != null && body.metadata() != null
                && !body.metadata().isNull() && !body.metadata().isMissingNode()) {
            JsonNode node = body.metadata();
            if (!node.isObject()) {
                return new Result<PathPlanDispatchVO>().error("metadata 必须是 JSON 对象");
            }
            metadataJson = node.toString();
        }
        return pathPlanService.dispatchMetadata(tenantId, taskId, metadataJson);
    }



    @Operation(summary = "查询设备GPS数据")
    @GetMapping("/{deviceId}/getState")
    public Result<String> getState(
            @PathVariable String deviceId,
            @RequestHeader(value = "X-User-Id", required = false) String tenantIdHeader,
            @Parameter(description = "租户 ID（必传）")
            @RequestParam("tenantId") String tenantIdParam) {
        String tenantId = (tenantIdHeader != null && !tenantIdHeader.isBlank())
                ? tenantIdHeader : tenantIdParam;
        log.info("[PathPlan] 收到设备状态查询请求 tenantId={}, deviceId={}", tenantId, deviceId);
        if (tenantId == null || tenantId.isBlank() || deviceId == null || deviceId.isBlank()) {
            log.warn("[PathPlan] 设备状态查询参数缺失 tenantId={}, deviceId={}", tenantId, deviceId);
            return new Result<String>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }

        // TODO 判断权限
        return pathPlanService.getState(deviceId);
    }


    @Operation(summary = "删除路径规划结果",
            description = "根据 taskId 和租户 ID 删除指定的路径规划记录。" +
                    "注意: 必须保证租户身份匹配，防止越权删除。",
            responses = {
                    @ApiResponse(responseCode = "200", description = "删除成功"),
                    @ApiResponse(responseCode = "400", description = "参数缺失 / 记录不存在或无权删除")
            })
    @DeleteMapping("/{taskId}")
    public Result<Boolean> deletePlanResult(
            @Parameter(description = "规划任务 ID") @PathVariable String taskId,
            @Parameter(description = "网关透传的租户 ID", hidden = true)
            @RequestHeader(value = "X-User-Id", required = false) String tenantIdHeader,
            @Parameter(description = "租户 ID（必传）")
            @RequestParam(value = "tenantId", required = true) String tenantIdParam) {

        // 1. 提取租户 ID（网关请求头优先）
        String tenantId = (tenantIdHeader != null && !tenantIdHeader.isBlank())
                ? tenantIdHeader : tenantIdParam;

        // 2. 基础参数校验
        if (tenantId == null || tenantId.isBlank() || taskId == null || taskId.isBlank()) {
            return new Result<Boolean>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }

        log.info("[PathPlan] 收到删除路径规划请求 tenantId={}, taskId={}", tenantId, taskId);
        return pathPlanService.deletePlanResult(tenantId, taskId);
    }


    @Operation(summary = "分页查询已下发的正式任务历史",
            description = "从下发表(path_plan_tasks)中分页查询某个租户所有已下发的路径规划任务，按时间倒序。",
            responses = {
                    @ApiResponse(responseCode = "200", description = "查询成功"),
                    @ApiResponse(responseCode = "400", description = "未通过网关访问 / 参数错误")
            })
    @GetMapping("/task/list")
    public Result<PageResult<PathPlanTaskDocument>> listTasks(
            @Parameter(description = "租户 ID（请求头优先）", hidden = true)
            @RequestHeader(value = "X-User-Id", required = false) String tenantIdHeader,
            @Parameter(description = "租户 ID")
            @RequestParam(value = "tenantId", required = true) String tenantIdParam,
            @Parameter(description = "页码，从 1 开始")
            @RequestParam(defaultValue = "1") Integer page,
            @Parameter(description = "每页大小，最大 100")
            @RequestParam(defaultValue = "10") Integer size) {

        String tenantId = (tenantIdHeader != null && !tenantIdHeader.isBlank())
                ? tenantIdHeader : tenantIdParam;
        if (tenantId == null || tenantId.isBlank()) {
            return new Result<PageResult<PathPlanTaskDocument>>()
                    .error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return pathPlanService.listTasksByTenant(tenantId, page, size);
    }

    @Operation(summary = "删除正式下发任务记录",
            description = "根据 dispatchId（而非 taskId）和租户 ID 删除指定的正式下发记录。注意防越权。",
            responses = {
                    @ApiResponse(responseCode = "200", description = "删除成功"),
                    @ApiResponse(responseCode = "400", description = "记录不存在或无权删除")
            })
    @DeleteMapping("/task/{dispatchId}")
    public Result<Boolean> deleteTaskResult(
            @Parameter(description = "下发任务唯一 ID (dispatchId)") @PathVariable String dispatchId,
            @Parameter(description = "网关透传的租户 ID", hidden = true)
            @RequestHeader(value = "X-User-Id", required = false) String tenantIdHeader,
            @Parameter(description = "租户 ID（必传）")
            @RequestParam(value = "tenantId", required = true) String tenantIdParam) {

        String tenantId = (tenantIdHeader != null && !tenantIdHeader.isBlank())
                ? tenantIdHeader : tenantIdParam;

        if (tenantId == null || tenantId.isBlank() || dispatchId == null || dispatchId.isBlank()) {
            return new Result<Boolean>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }

        log.info("[PathPlan] 收到删除下发任务请求 tenantId={}, dispatchId={}", tenantId, dispatchId);
        return pathPlanService.deleteTaskResult(tenantId, dispatchId);
    }
}
