package com.ovis.cloud.pathplanning.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * 路径规划结果列表项。
 */
@Schema(description = "路径规划结果列表项")
public record PathPlanItemVO(
        @Schema(description = "规划任务 ID") String taskId,
        @Schema(description = "租户 ID") String tenantId,
        @Schema(description = "算法版本") String algorithmVersion,
        @Schema(description = "算法生成时间戳（毫秒）") Long timestamp,
        @Schema(description = "服务端受理时间戳（毫秒）") Long receivedAt,
        @Schema(description = "metadata 是否已派发") Boolean metadataDispatched,
        @Schema(description = "metadata 派发时间戳（毫秒）") Long metadataDispatchedAt,
        @Schema(description = "扩展元数据") Map<String, Object> metadata
) {}

