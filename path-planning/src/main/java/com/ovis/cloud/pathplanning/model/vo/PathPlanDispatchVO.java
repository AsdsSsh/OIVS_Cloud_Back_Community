package com.ovis.cloud.pathplanning.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 路径规划元数据派发响应。
 * <p>
 * 新版 metadata 顶层包含 {@code ros_task_payloads} 数组，每个元素是一个设备的独立规划。
 * 服务端会为每个设备生成一条独立的下发记录与 Redis Stream 消息，
 * 因此返回内容包含该次派发产生的所有设备级条目。
 */
@Schema(description = "路径规划 metadata 派发响应")
public record PathPlanDispatchVO(
        @Schema(description = "前端关联的规划任务 ID（草稿 taskId）") String taskId,
        @Schema(description = "派发时间戳（毫秒）") Long dispatchedAt,
        @Schema(description = "本次派发的设备级条目数量") Integer dispatchedCount,
        @Schema(description = "每个设备的派发明细") List<DispatchItem> items
) {

    /**
     * 单个设备的派发明细。
     */
    @Schema(description = "单设备派发明细")
    public record DispatchItem(
            @Schema(description = "下发流水唯一 ID") String dispatchId,
            @Schema(description = "目标设备硬件 ID") String deviceId,
            @Schema(description = "设备侧任务 ID（来自 ros_task_payload.task_id）") String deviceTaskId,
            @Schema(description = "ros_task_payloads 数组中的索引") Integer payloadIndex
    ) {}
}
