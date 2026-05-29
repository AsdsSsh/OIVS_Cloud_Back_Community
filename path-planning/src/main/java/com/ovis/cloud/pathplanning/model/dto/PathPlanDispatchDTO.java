package com.ovis.cloud.pathplanning.model.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 路径规划 metadata 派发请求体。
 * <p>
 * metadata 为可选字段：
 * <ul>
 *   <li>传入时：优先使用请求体中的 metadata 下发，不查数据库</li>
 *   <li>未传或为空时：后续由 service 回退查询数据库中的 doc.metadata</li>
 * </ul>
 */
@Schema(description = "路径规划 metadata 派发请求")
public record PathPlanDispatchDTO(

        @Schema(description = "租户 ID")
        String tenantId,

        @Schema(description = "可选 metadata；传入时优先使用该字段下发")
        JsonNode metadata

) {
}

