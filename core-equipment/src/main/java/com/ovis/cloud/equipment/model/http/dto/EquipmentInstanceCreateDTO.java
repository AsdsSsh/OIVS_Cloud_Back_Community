package com.ovis.cloud.equipment.model.http.dto;

import model.constants.ProtocolType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "创建装备实例请求")
public record EquipmentInstanceCreateDTO(
        @Schema(description = "实例名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "3号楼温湿度传感器-01")
        String name,
        @Schema(description = "关联的模板ID（可选）", example = "tpl_001")
        String templateId,
        @Schema(description = "设备类型（用于展示/搜索）", example = "传感器")
        String type,
        @Schema(description = "描述", example = "部署在3号楼的温湿度传感器")
        String description,
        @Schema(description = "协议类型（枚举列表，支持多选：mqtt/http/websocket）", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"mqtt\",\"http\"]")
        List<ProtocolType> protocol,
        @Schema(description = "设备图片URL", example = "")
        String image,
        @Schema(description = "数据模型（JSON 格式）", example = "{\"temperature\":{\"type\":\"float\",\"unit\":\"℃\"}}")
        String dataModel,
        @Schema(description = "位置信息（JSON 格式）", example = "{\"latitude\":30.5,\"longitude\":114.3,\"address\":\"武汉市\"}")
        String location,
        @Schema(description = "设备标签（JSON数组）", example = "[\"测试\",\"运行\"]")
        String tags,
        @Schema(description = "所属租户ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "tenant_001")
        String tenantId
) {}
