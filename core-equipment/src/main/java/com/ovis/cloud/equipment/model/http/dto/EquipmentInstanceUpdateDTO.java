package com.ovis.cloud.equipment.model.http.dto;

import model.constants.ProtocolType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "更新装备实例请求")
public record EquipmentInstanceUpdateDTO(
        @Schema(description = "实例名称", example = "3号楼温湿度传感器-02")
        String name,
        @Schema(description = "关联的模板ID（可选）", example = "tpl_001")
        String templateId,
        @Schema(description = "设备类型（用于展示/搜索）", example = "传感器")
        String type,
        @Schema(description = "描述", example = "第二代温湿度传感器")
        String description,
        @Schema(description = "协议类型（枚举列表，支持多选：mqtt/http/websocket）", example = "[\"mqtt\",\"websocket\"]")
        List<ProtocolType> protocol,
        @Schema(description = "设备图片URL", example = "")
        String image,
        @Schema(description = "数据模型（JSON 格式）", example = "{\"temperature\":{\"type\":\"float\",\"unit\":\"℃\"}}")
        String dataModel,
        @Schema(description = "位置信息（JSON 格式）", example = "{\"latitude\":30.5,\"longitude\":114.3,\"address\":\"武汉市\"}")
        String location,
        @Schema(description = "设备标签（JSON数组）", example = "[\"测试\",\"运行\"]")
        String tags
) {}
