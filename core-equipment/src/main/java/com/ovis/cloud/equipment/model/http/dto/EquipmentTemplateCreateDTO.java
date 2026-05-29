package com.ovis.cloud.equipment.model.http.dto;

import model.constants.ProtocolType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "创建装备模板请求")
public record EquipmentTemplateCreateDTO(
        @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "温湿度传感器")
        String name,
        @Schema(description = "设备类型/分类", example = "传感器")
        String type,
        @Schema(description = "模板描述", example = "用于监测环境温湿度的传感器模板")
        String description,
        @Schema(description = "协议类型（枚举列表，支持多选：mqtt/http/websocket）", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"mqtt\",\"http\"]")
        List<ProtocolType> protocol,
        @Schema(description = "模板图片URL", example = "")
        String image,
        @Schema(description = "数据模型（JSON 格式）", example = "{\"temperature\":{\"type\":\"float\",\"unit\":\"℃\"},\"humidity\":{\"type\":\"float\",\"unit\":\"%\"}}")
        String dataModel,
        @Schema(description = "所属租户ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "tenant_001")
        String tenantId
) {}
