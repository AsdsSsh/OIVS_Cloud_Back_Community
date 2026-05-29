package com.ovis.cloud.messageengine.service;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.ovis.cloud.messageengine.model.CommandResult;
import com.ovis.cloud.messageengine.model.DeviceCommand;
import com.ovis.cloud.messageengine.protocol.ProtocolDispatcher;
import config.RedisStreamConstants;
import config.RedisStreamPublisher;
import model.constants.builder.CommandType;
import model.constants.builder.MQTTTopicBuilder;
import lombok.extern.slf4j.Slf4j;
import model.mqtt.message.PathPlanTaskControlMessage;
import model.mqtt.message.WebRTCMessageDownLink;
import model.webrtcmessage.WebRTCToMessage;
import org.eclipse.paho.client.mqttv3.IMqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * 指令消费者（Redis Stream 版）
 * 从 Redis Stream 接收 core-equipment 发送的设备指令，
 * 通过 ProtocolDispatcher 分发到对应的协议适配器，
 * 并将结果回传。
 *
 * 注意：消费者注册在 RedisStreamConsumerConfig 中，
 * 本类中的 onXxx 方法由 Stream listener 回调。
 */
@Slf4j
@Service
public class CommandConsumerService {

    private final ProtocolDispatcher protocolDispatcher;
    private final RedisStreamPublisher streamPublisher;
    private final IMqttClient mqttClient;

    @Value("${mqtt.broker.default-qos:0}")
    private int defaultQos;

    public CommandConsumerService(ProtocolDispatcher protocolDispatcher,
                                  RedisStreamPublisher streamPublisher,
                                  IMqttClient mqttClient) {
        this.protocolDispatcher = protocolDispatcher;
        this.streamPublisher = streamPublisher;
        this.mqttClient = mqttClient;
    }

    /**
     * 消费设备指令请求（由 Redis Stream listener 回调）
     */
    public void onDeviceCommandRequest(String message) {
        log.info("收到设备指令请求: {}", message);
        System.out.println("消费者收到消息: " + message);
        DeviceCommand command;
        try {
            command = JSONUtil.toBean(message, DeviceCommand.class);
        } catch (Exception e) {
            log.error("指令消息解析失败: {}", e.getMessage(), e);
            return;
        }

        if (command.getDeviceId() == null || command.getDeviceId().isBlank()) {
            log.error("指令缺少 deviceId, commandId={}", command.getCommandId());
            return;
        }

        if (command.getTimeout() == null) {
            command.setTimeout(10000L);
        }

        CommandResult result = protocolDispatcher.dispatch(command);
        sendCommandResult(result);
    }

    /**
     * 消费 WebRTC 信令指令（由 Redis Stream listener 回调）
     *
     * @param message   消息体 JSON
     * @param targetId  目标设备 ID（从 Stream record 的 _key 字段读取）
     */
    public void onSignalCommandRequest(String message, String targetId) {
        log.info("[WebRTC Signal] 收到信令消息: {}, targetId={}", message, targetId);

        WebRTCToMessage webRTCToMessage = JSONUtil.toBean(message, WebRTCToMessage.class);
        String tenantId = webRTCToMessage.getFrom();
        String channelId = webRTCToMessage.getChannelId();
        if (channelId == null || channelId.isBlank()) {
            channelId = "cyberdog_main";
        }

        Map<String, Object> signalMap = new HashMap<>();
        signalMap.put("type", webRTCToMessage.getType());
        if (webRTCToMessage.getPayload() != null) {
            signalMap.putAll(webRTCToMessage.getPayload());
        }
        String signalJson = JSONUtil.toJsonStr(signalMap);

        String topic = MQTTTopicBuilder.buildTopic(tenantId, targetId, CommandType.DOWN_CLOUD_DEVICE);

        WebRTCMessageDownLink webRTCMessageDownLink = WebRTCMessageDownLink.builder()
                .msg_type("media_ctrl")
                .msg_version("1.0")
                .device_id(targetId)
                .action("start")
                .protocol("webrtc")
                .channel_id(channelId)
                .signal_json(signalJson)
                .build();

        try {
            MqttMessage mqttMessage = new MqttMessage(JSONUtil.toJsonStr(webRTCMessageDownLink).getBytes(StandardCharsets.UTF_8));
            mqttMessage.setQos(defaultQos);
            mqttMessage.setRetained(false);
            mqttClient.publish(topic, mqttMessage);
            log.info("[WebRTC Signal] MQTT 下发成功, topic={}, deviceId={}, type={}, channelId={}",
                    topic, targetId, webRTCToMessage.getType(), channelId);
        } catch (Exception e) {
            log.error("[WebRTC Signal] MQTT 下发失败, topic={}, deviceId={}, error={}",
                    topic, targetId, e.getMessage(), e);
        }
    }

    /**
     * 将指令执行结果发送到 Redis Stream
     */
    private void sendCommandResult(CommandResult result) {
        try {
            String resultJson = JSONUtil.toJsonStr(result);
            streamPublisher.publish(RedisStreamConstants.STREAM_DEVICE_DATA_REQUEST, result.getDeviceId(), resultJson);
            log.info("指令结果已回传, commandId={}, success={}", result.getCommandId(), result.isSuccess());
        } catch (Exception e) {
            log.error("指令结果回传失败, commandId={}, error={}", result.getCommandId(), e.getMessage(), e);
        }
    }

    /**
     * 消费路径规划 metadata 派发请求（由 Redis Stream listener 回调）。
     * <p>
     * Stream 字段：
     * <ul>
     *   <li>_key = taskId</li>
     *   <li>payload = JSON{tenantId, taskId, timestamp, metadata}</li>
     * </ul>
     * 处理流程：
     * <ol>
     *   <li>解析 payload，校验 taskId / metadata 非空</li>
     *   <li>将整个 metadata 序列化为 task_params_json</li>
     *   <li>组装下行报文（msg_version=1.0, action=start, task_type=default_task, timestamp_ns=纪元纳秒）</li>
     *   <li>发布到固定 MQTT 主题 {@code /uran/core/downlink/task_ctrl}</li>
     * </ol>
     */
    public void onPathPlanMetadataRequest(String payload, String taskId) {
        log.info("[PathPlan-Metadata] 收到路径规划派发请求 taskId={}, payload={}", taskId, payload);

        if (payload == null || payload.isBlank()) {
            log.error("[PathPlan-Metadata] payload 为空，丢弃 taskId={}", taskId);
            return;
        }

        // 1. 解析 Stream payload
        JSONObject payloadJson;
        try {
            payloadJson = JSONUtil.parseObj(payload);
        } catch (Exception e) {
            log.error("[PathPlan-Metadata] payload 解析失败 taskId={}, error={}", taskId, e.getMessage(), e);
            return;
        }

        // taskId 优先取 payload 内的字段，回退到 Stream _key
        String resolvedTaskId = payloadJson.getStr("taskId");
        if (resolvedTaskId == null || resolvedTaskId.isBlank()) {
            resolvedTaskId = taskId;
        }
        if (resolvedTaskId == null || resolvedTaskId.isBlank()) {
            log.error("[PathPlan-Metadata] taskId 缺失，丢弃 payload={}", payload);
            return;
        }

        // metadata 必须存在，否则下行 task_params_json 无意义
        Object metadata = payloadJson.get("metadata");
        if (metadata == null) {
            log.error("[PathPlan-Metadata] metadata 缺失，拒绝下发 taskId={}", resolvedTaskId);
            return;
        }
        String taskParamsJson = JSONUtil.toJsonStr(metadata);
        if (taskParamsJson == null || taskParamsJson.isBlank() || "null".equals(taskParamsJson)) {
            log.error("[PathPlan-Metadata] metadata 序列化为空，拒绝下发 taskId={}", resolvedTaskId);
            return;
        }

        // 2. 生成纪元纳秒时间戳（message-engine 在发布前生成，避免链路延迟）
        Instant now = Instant.now();
        long timestampNs = now.getEpochSecond() * 1_000_000_000L + now.getNano();

        // 3. 组装下行报文
        PathPlanTaskControlMessage downlink = PathPlanTaskControlMessage.builder()
                .msg_type("task_ctrl")
                .msg_version("1.0")
                .task_id(resolvedTaskId)
                .action("start")
                .task_type("default_task")
                .task_params_json(taskParamsJson)
                .timestamp_ns(timestampNs)
                .build();

        // 4. 发布到固定主题 /oivs/{tenant_id}/{device_id}/down
        String topic = MQTTTopicBuilder.buildTopic(
                payloadJson.getStr("tenantId"),
                payloadJson.getStr("deviceId"),
                CommandType.DOWN_CLOUD_DEVICE
        );
        log.info("[PathPlan-Metadata] 发布 MQTT 下行 taskId={} 到 topic={}", resolvedTaskId, topic);
        try {
            MqttMessage mqttMessage = new MqttMessage(
                    JSONUtil.toJsonStr(downlink).getBytes(StandardCharsets.UTF_8));
            mqttMessage.setQos(defaultQos);
            mqttMessage.setRetained(false);
            mqttClient.publish(topic, mqttMessage);
            log.info("[PathPlan-Metadata] MQTT 下发成功 topic={}, taskId={}, timestampNs={}",
                    topic, resolvedTaskId, timestampNs);
        } catch (Exception e) {
            log.error("[PathPlan-Metadata] MQTT 下发失败 topic={}, taskId={}, error={}",
                    topic, resolvedTaskId, e.getMessage(), e);
        }
    }
}
