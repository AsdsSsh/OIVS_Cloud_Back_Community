package com.ovis.cloud.messageengine.protocol;

import cn.hutool.json.JSONUtil;
import com.ovis.cloud.messageengine.model.CommandResult;
import com.ovis.cloud.messageengine.model.DeviceCommand;
import model.constants.ProtocolType;
import model.constants.builder.CommandType;
import model.constants.builder.MQTTTopicBuilder;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.IMqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * MQTT 协议适配器
 * 通过 MQTT Broker 向设备下发指令
 */
@Slf4j
@Component
public class MqttProtocolAdapter implements ProtocolAdapter {

    private final IMqttClient mqttClient;

    @Value("${mqtt.broker.default-qos:0}")
    private int defaultQos;

    public MqttProtocolAdapter(IMqttClient mqttClient) {
        this.mqttClient = mqttClient;
    }

    @Override
    public ProtocolType supportedProtocol() {
        return ProtocolType.MQTT;
    }

    @Override
    public CommandResult sendCommand(DeviceCommand command) {
        // 确定目标 topic：优先使用指令中指定的 mqttTopic，否则通过 MQTTTopicBuilder 构建下行 Topic
        String topic = command.getMqttTopic();
        if (topic == null || topic.isBlank()) {
            topic = MQTTTopicBuilder.buildTopic(command.getTenantId(), command.getDeviceId(), CommandType.DOWN_CLOUD_DEVICE);
        }

        String payloadJson = JSONUtil.toJsonStr(command.getPayload());
        log.info("[MQTT] 向设备 {} 发送指令, topic={}, payload={}", command.getDeviceId(), topic, payloadJson);

        try {
            MqttMessage message = new MqttMessage(payloadJson.getBytes(StandardCharsets.UTF_8));
            message.setQos(defaultQos);
            // 先不保留消息
            message.setRetained(false);
            mqttClient.publish(topic, message);

            log.info("[MQTT] 指令发送成功, commandId={}", command.getCommandId());
            return CommandResult.builder()
                    .commandId(command.getCommandId())
                    .deviceId(command.getDeviceId())
                    .success(true)
                    .protocol(ProtocolType.MQTT)
                    .message("MQTT 指令发送成功")
                    .timestamp(System.currentTimeMillis())
                    .tenantId(command.getTenantId())
                    .build();
        } catch (Exception e) {
            log.error("[MQTT] 指令发送失败, commandId={}, error={}", command.getCommandId(), e.getMessage(), e);
            return CommandResult.builder()
                    .commandId(command.getCommandId())
                    .deviceId(command.getDeviceId())
                    .success(false)
                    .protocol(ProtocolType.MQTT)
                    .message("MQTT 指令发送失败: " + e.getMessage())
                    .timestamp(System.currentTimeMillis())
                    .tenantId(command.getTenantId())
                    .build();
        }
    }

    @Override
    public boolean isAvailable() {
        return mqttClient != null && mqttClient.isConnected();
    }
}

