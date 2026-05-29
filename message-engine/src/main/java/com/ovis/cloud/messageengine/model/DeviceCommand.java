package com.ovis.cloud.messageengine.model;

import model.constants.ProtocolType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 设备指令消息 - 从 Redis Stream 接收的结构化 JSON
 * core-equipment 通过 Redis Stream 发送指令到 message-engine
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceCommand {
    /** 指令唯一ID */
    private String commandId;
    /** 目标设备ID */
    private String deviceId;

    private ProtocolType protocol;
    /** 指令类型，如：property_set / service_invoke / config_push */
    private String commandType;
    /** 指令负载数据 */
    private Map<String, Object> payload;
    // MQTT Topic
    private String mqttTopic;
    // 超时时间（毫秒），默认 10000
    private Long timeout;
    /** 请求时间戳 */
    private Long timestamp;
    /** 租户ID */
    private String tenantId;
    // MQTT 消息质量
    private Integer QoS;
}

