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
@Schema(description = "设备键位映射响应")
public class KeyMappingVO {

    @Schema(description = "租户 ID")
    private String tenantId;

    @Schema(description = "设备 ID（命中 device 来源时为请求设备；命中 tenant/preset 回退时同样回显请求 deviceId）")
    private String deviceId;

    @Schema(description = "协议版本：v1 / v2")
    private String protocolVersion;

    @Schema(description = "派生自的预设 ID（可空）")
    private String presetId;

    @Schema(description = "数据来源：device=设备自定义，tenant=租户级回退（历史兼容），preset=平台默认预设",
            allowableValues = {"device", "tenant", "preset"})
    private String source;

    @Schema(description = "完整映射对象（JSON）。schemaVersion=2.0：functionMap 以「功能ID -> {key, type, axis, sign, action, label}」组织；未设置按键时 key=\"\"。")
    private Map<String, Object> mapping;

    @Schema(description = "乐观锁版本号；下次更新需带上此值")
    private Long version;

    @Schema(description = "最近修改人 userId")
    private String updatedBy;

    @Schema(description = "创建时间")
    private String createdAt;

    @Schema(description = "更新时间")
    private String updatedAt;
}
