package model.mqtt;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 设备上行注册/订阅请求 JSON 结构
 * 设备首次上线时通过 MQTT UP_SUBSCRIBE Topic 发送此消息
 * 示例 JSON:
 * {
 *   "tenantId": "tenant-001",
 *   "deviceId": "device-abc",
 *   "templateId": "tpl-123",
 *   "token": "xxxxx",
 *   "timestamp": 1709901234567
 * }
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceSubscribeRequest {
    /** 设备ID */
    private String deviceId;

    /** 模板ID（可选） */
    private String templateId;

    /** 设备认证 Token（可选） */
    private String token;

    /** 租户ID*/
    private String tenantId;
}

