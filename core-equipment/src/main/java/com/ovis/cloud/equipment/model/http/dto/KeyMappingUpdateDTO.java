package com.ovis.cloud.equipment.model.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * 更新设备键位映射请求体。
 * <p>
 * 主维度为 (deviceId, protocolVersion)：每个设备在每个协议版本下仅一行。
 * mapping 为整包替换；version 为乐观锁，必须与服务端当前值一致才会接受。
 * 首次创建时 version 传 0 或 null。
 * <p>
 * <b>schemaVersion 2.0 契约（一次性切换）</b>：mapping 必须形如
 * <pre>{"schemaVersion":"2.0","protocolVersion":"v2","functionMap":{
 *   "forward": {"key":"KeyW","type":"axis","axis":"linearVelX","sign":1,"label":"前进"},
 *   "backward":{"key":"",   "type":"axis","axis":"linearVelX","sign":-1,"label":"后退"}
 * }}</pre>
 * 其中 key 为按键码字符串；未设置时填 ""；服务端会拒绝重复按键。
 */
public record KeyMappingUpdateDTO(
        @Schema(description = "租户 ID（主账号或子账号）", requiredMode = Schema.RequiredMode.REQUIRED)
        String tenantId,

        @Schema(description = "设备 ID（必填，必须属于该 tenantId）", requiredMode = Schema.RequiredMode.REQUIRED)
        String deviceId,

        @Schema(description = "协议版本：v1 / v2", requiredMode = Schema.RequiredMode.REQUIRED, example = "v2")
        String protocolVersion,

        @Schema(description = "派生自的预设 ID（可空，自定义时不填）", example = "default-v2")
        String presetId,

        @Schema(description = "完整映射对象（JSON）。schemaVersion=2.0，必须包含 functionMap：" +
                "{ functionId: { key:'KeyW' | '', type, axis, sign, action, label } }；非空 key 不可重复。")
        Map<String, Object> mapping,

        @Schema(description = "乐观锁版本号；首次写入传 0，其后传上一次返回的 version")
        Long version
) {
}
