package com.ovis.cloud.equipment.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "键位映射默认预设响应")
public class KeyPresetVO {

    @Schema(description = "预设 ID", example = "default-v2")
    private String id;

    @Schema(description = "预设名称")
    private String name;

    @Schema(description = "协议版本：v1 / v2")
    private String protocolVersion;

    @Schema(description = "描述")
    private String description;

    @Schema(description = "完整映射对象（JSON）")
    private Map<String, Object> mapping;

    @Schema(description = "是否为默认预设")
    private Boolean isDefault;

    @Schema(description = "创建时间")
    private String createdAt;

    @Schema(description = "更新时间")
    private String updatedAt;
}

