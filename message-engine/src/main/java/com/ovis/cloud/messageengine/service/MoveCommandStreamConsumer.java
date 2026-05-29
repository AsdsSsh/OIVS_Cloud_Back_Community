package com.ovis.cloud.messageengine.service;

import lombok.extern.slf4j.Slf4j;
import model.constants.builder.CommandType;
import model.constants.builder.MQTTTopicBuilder;
import org.eclipse.paho.client.mqttv3.IMqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 运控指令 Redis Stream 消费者。
 * <p>
 * 运控指令 Redis Stream 消费者。
 * <p>
 * 从 Redis Stream 读取运控指令后通过 MQTT 下发给设备。
 * <p>
 * 链路：
 * <pre>
 *   WS → core-equipment/HT → Redis Stream → message-engine → MQTT
 * </pre>
 * <p>
 * Stream 消息字段：
 * <pre>
 *   tenantId        租户 ID
 *   deviceId        设备 ID
 *   payload         MoveCommand JSON
 *   wsReceiveMs     WS 收到二进制帧的时刻
 *   streamProduceMs Redis XADD 前的时刻
 * </pre>
 */
@Slf4j
@Service("moveCommandStreamConsumer")
public class MoveCommandStreamConsumer
        implements StreamListener<String, MapRecord<String, String, String>> {

    private final IMqttClient mqttClient;
    private final MoveCommandMetrics moveCommandMetrics;

    @Value("${mqtt.broker.default-qos:0}")
    private int defaultQos;

    public MoveCommandStreamConsumer(IMqttClient mqttClient,
                                     MoveCommandMetrics moveCommandMetrics) {
        this.mqttClient = mqttClient;
        this.moveCommandMetrics = moveCommandMetrics;
    }

    @Override
    public void onMessage(MapRecord<String, String, String> message) {
        long streamConsumeMs = System.currentTimeMillis();

        Map<String, String> fields = message.getValue();
        String tenantId        = fields.get("tenantId");
        String deviceId        = fields.get("deviceId");
        String payload         = fields.get("payload");
        Long wsReceiveMs       = parseLong(fields.get("wsReceiveMs"));
        Long streamProduceMs   = parseLong(fields.get("streamProduceMs"));

        if (tenantId == null || deviceId == null || payload == null) {
            log.error("[MoveCmd-Stream] 消息缺少必填字段, tenantId={}, deviceId={}", tenantId, deviceId);
            return;
        }

        // 丢弃过期指令：超过 200ms 的运控消息已无意义
        if (wsReceiveMs != null && wsReceiveMs > 0 && streamConsumeMs - wsReceiveMs > 200) {
            log.debug("[MoveCmd-Stream] 丢弃过期指令, deviceId={}, age={}ms",
                    deviceId, streamConsumeMs - wsReceiveMs);
            return;
        }

        // 构建 MQTT 下行 Topic:  /oivs/{tenantId}/{deviceId}/down
        String topic = MQTTTopicBuilder.buildTopic(tenantId, deviceId, CommandType.DOWN_CLOUD_DEVICE);

        try {
            MqttMessage mqttMessage = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
            mqttMessage.setQos(defaultQos);
            mqttMessage.setRetained(false);
            mqttClient.publish(topic, mqttMessage);

            // 性能埋点：MQTT 发布完成
            long mqttPublishMs = System.currentTimeMillis();
            if (wsReceiveMs != null && wsReceiveMs > 0) {
                if (streamProduceMs != null && streamProduceMs > 0) {
                    // 四段完整链路：本地处理 + Redis中转 + DE处理 + MQTT
                    moveCommandMetrics.record(wsReceiveMs, streamProduceMs, streamConsumeMs, mqttPublishMs);
                } else {
                    // 旧三段兼容
                    moveCommandMetrics.record(wsReceiveMs, streamConsumeMs, mqttPublishMs);
                }
            }

            log.debug("[MoveCmd-Stream] MQTT 下发成功, topic={}, deviceId={}", topic, deviceId);
        } catch (Exception e) {
            log.error("[MoveCmd-Stream] MQTT 下发失败, topic={}, deviceId={}, error={}",
                    topic, deviceId, e.getMessage(), e);
        }
    }

    private Long parseLong(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

