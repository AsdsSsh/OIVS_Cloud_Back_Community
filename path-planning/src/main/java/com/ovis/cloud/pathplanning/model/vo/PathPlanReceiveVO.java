package com.ovis.cloud.pathplanning.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 路径规划结果接收响应体。
 */
@Schema(description = "路径规划结果接收响应")
public record PathPlanReceiveVO(
        @Schema(description = "规划任务 ID", example = "task_20260504_0001")
        String taskId,

        @Schema(description = "服务端受理时间戳（毫秒）", example = "1746345601234")
        Long receivedAt
) {}

