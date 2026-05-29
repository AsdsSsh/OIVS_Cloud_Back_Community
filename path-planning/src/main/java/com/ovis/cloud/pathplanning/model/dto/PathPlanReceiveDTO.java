package com.ovis.cloud.pathplanning.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * 算法侧上报的路径规划结果 DTO。
 * <p>
 * path-planning 接收后，会处理并通过 Redis Stream 异步转发至 message-engine，
 * 必要数据另行持久化。
 */
@Schema(description = "路径规划结果上报请求体")
public record PathPlanReceiveDTO(
        @Schema(description = "规划任务 ID（算法侧生成，唯一）",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "task_20260504_0001")
        String taskId,

        @Schema(description = "所属租户 ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "tenant_001")
        String tenantId,

        @Schema(description = "规划算法版本", example = "v1.0.0")
        String algorithmVersion,

        @Schema(description = "规划生成时间戳（毫秒）", example = "1746345600000")
        Long timestamp,

        @Schema(description = "元数据")
        Map<String, Object> metadata
) {}

