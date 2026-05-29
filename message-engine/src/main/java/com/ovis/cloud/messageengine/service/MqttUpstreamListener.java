package com.ovis.cloud.messageengine.service;

import cn.hutool.json.JSONUtil;
import com.ovis.cloud.messageengine.event.MqttReconnectedEvent;
import config.RedisStreamConstants;
import config.RedisStreamPublisher;
import model.mqtt.DeviceSubscribeRequest;
import model.constants.builder.CommandType;
import model.constants.builder.MQTTTopicBuilder;
import lombok.extern.slf4j.Slf4j;
import model.mqtt.message.EquipmentMQTTHeartbeatUplink;
import org.eclipse.paho.client.mqttv3.IMqttClient;
import org.eclipse.paho.client.mqttv3.IMqttMessageListener;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MQTT 上行消息监听器
 * <ol>
 *   <li>按租户级通配订阅所有上行 Topic（/oivs/{tenantId}/+/{commandType}）</li>
 *   <li>已订阅的租户列表持久化到 Redis，服务重启后自动恢复</li>
 *   <li>监听 {@link MqttReconnectedEvent}，断线重连后立即重新注册 per-topic listener</li>
 *   <li>各 Topic 消息按 msg_type 路由到对应的 Redis Stream 供上游微服务消费</li>
 * </ol>
 *
 * 订阅触发由 Redis Stream 消费者接收（见 {@link RedisStreamConsumerConfig} 中注册的
 * tenantSubscribe / deviceSubscribe 消费者）。
 */
@Slf4j
@Service
public class MqttUpstreamListener {

    /** Redis Key：已订阅租户 Set */
    private static final String REDIS_KEY_SUBSCRIBED_TENANTS = "dispatch:mqtt:subscribed-tenants";

    private final IMqttClient mqttClient;
    private final RedisStreamPublisher streamPublisher;
    private final StringRedisTemplate redisTemplate;

    // 已订阅租户集合（内存），防止重复订阅。key = tenantId
    private final Set<String> subscribedTenants = ConcurrentHashMap.newKeySet();

    // 待订阅租户集合：MQTT 未连接时暂存，连接后重试
    private final Set<String> pendingTenants = ConcurrentHashMap.newKeySet();

    // 上次检测到的连接状态，用于检测 "断开→连接" 跳变
    private volatile boolean lastKnownConnected = false;

    public MqttUpstreamListener(IMqttClient mqttClient,
                                 RedisStreamPublisher streamPublisher,
                                 StringRedisTemplate redisTemplate) {
        this.mqttClient = mqttClient;
        this.streamPublisher = streamPublisher;
        this.redisTemplate = redisTemplate;
    }


    /**
     * 应用启动完成后，从 Redis 恢复已订阅的租户列表并重新订阅
     */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverFromRedis() {
        log.info("[MQTT] 应用启动完成，开始从 Redis 恢复订阅...");
        try {
            Set<String> tenantIds = redisTemplate.opsForSet().members(REDIS_KEY_SUBSCRIBED_TENANTS);
            if (tenantIds == null || tenantIds.isEmpty()) {
                log.info("[MQTT] Redis 中无已订阅租户，等待 Stream 通知");
                return;
            }
            log.info("[MQTT] 从 Redis 恢复 {} 个租户订阅: {}", tenantIds.size(), tenantIds);
            for (String tenantId : tenantIds) {
                subscribeTenant(tenantId);
            }
        } catch (Exception e) {
            log.error("[MQTT] 从 Redis 恢复订阅失败: {}", e.getMessage(), e);
        }
    }

    // ==================== 重连事件处理 ====================

    /**
     * 监听 MQTT 重连事件，立即重新注册 per-topic listener
     * <p>
     * cleanSession=false 时 broker 保留订阅，但 Paho 客户端的 per-topic listener 在重连后
     * 仍然有效（同进程内内存未丢失）。此事件主要用于处理 pending 队列和确认连接状态。
     * <p>
     * 进程重启场景由 {@link #recoverFromRedis()} 处理。
     */
    @EventListener
    public void onMqttReconnected(MqttReconnectedEvent event) {
        if (!event.isReconnect()) {
            // 首次连接，由 recoverFromRedis / Redis Stream 通知触发订阅
            log.info("[MQTT] 首次连接完成，等待订阅触发");
            lastKnownConnected = true;
            return;
        }

        log.info("[MQTT] 收到重连事件，立即处理待订阅队列和重新注册 listener");
        lastKnownConnected = true;

        // cleanSession=false 时，broker 侧订阅仍在，但客户端侧 listener 可能需要重新注册
        // 将已订阅租户移到 pending 重新走一遍 subscribe 流程以重新注册 listener
        if (!subscribedTenants.isEmpty()) {
            pendingTenants.addAll(subscribedTenants);
            subscribedTenants.clear();
        }

        // 立即处理 pending 队列
        for (String tenantId : new HashSet<>(pendingTenants)) {
            subscribeTenant(tenantId);
        }
    }

    // ==================== Redis Stream 触发订阅（由 RedisStreamConsumerConfig 中的 listener 回调） ====================

    /**
     * 处理租户订阅通知（由 Redis Stream 消费者回调）
     */
    public void onTenantSubscribeRequest(String message) {
        log.info("[RedisStream] 收到租户订阅通知: {}", message);
        try {
            List<String> tenantIds = JSONUtil.toList(message.trim(), String.class);
            for (String tenantId : tenantIds) {
                if (tenantId != null && !tenantId.isBlank()) {
                    subscribeTenant(tenantId);
                }
            }
            log.info("[RedisStream] 租户订阅完成, 数量={}", tenantIds.size());
        } catch (Exception e) {
            log.error("[RedisStream] 处理租户订阅通知失败, message={}, error={}", message, e.getMessage(), e);
        }
    }

    /**
     * 处理设备订阅通知（由 Redis Stream 消费者回调）
     */
    public void onDeviceSubscribeRequest(String message) {
        log.info("[RedisStream] 收到设备订阅通知: {}", message);
        try {
            cn.hutool.json.JSONObject json = JSONUtil.parseObj(message.trim());
            String tenantId = json.getStr("tenantId");

            if (tenantId == null || tenantId.isBlank()) {
                log.warn("[RedisStream] 设备订阅通知缺少 tenantId, 丢弃, message={}", message);
                return;
            }

            subscribeTenant(tenantId);
            log.info("[RedisStream] 设备订阅通知处理完成, tenantId={}", tenantId);
        } catch (Exception e) {
            log.error("[RedisStream] 处理设备订阅通知失败, message={}, error={}", message, e.getMessage(), e);
        }
    }

    // ==================== 订阅管理 ====================

    /**
     * 为指定租户订阅所有上行通配 Topic:
     * <pre>
     *   /oivs/{tenantId}/+/up         (通用上行数据 + 设备订阅请求)
     *   /oivs/{tenantId}/+/heartbeat  (设备心跳)
     *   /oivs/{tenantId}/+/state      (设备状态)
     * </pre>
     * 使用 MQTT 通配符 "+" 匹配所有 deviceId，无需逐设备订阅。
     * 订阅成功后持久化到 Redis。
     */
    public void subscribeTenant(String tenantId) {
        if (!mqttClient.isConnected()) {
            pendingTenants.add(tenantId);
            log.warn("[MQTT] 客户端未连接，租户 {} 已加入待订阅队列，等待重连后自动订阅", tenantId);
            return;
        }
        if (!subscribedTenants.add(tenantId)) {
            log.debug("[MQTT] 租户 {} 已订阅，跳过重复订阅", tenantId);
            return;
        }

        // 使用通配符 "+" 代替 deviceId，一次性覆盖该租户下所有设备
        Map<CommandType, String> topics = MQTTTopicBuilder.buildAllSubscribeTopics(tenantId, "+");
        for (Map.Entry<CommandType, String> entry : topics.entrySet()) {
            CommandType type = entry.getKey();
            String topic = entry.getValue();
            try {
                // "up" Topic 需要同时处理设备订阅请求和通用上行数据
                IMqttMessageListener listener = (type == CommandType.UP_GENERAL_DATA)
                        ? this::handleUpTopicMessage
                        : (t, msg) -> routeMessage(t, msg, type);

                mqttClient.subscribe(topic, type.getDefaultQos(), listener);
                log.info("[MQTT] 已订阅租户通配 Topic: {} (类型={}, tenant={})", topic, type, tenantId);
            } catch (Exception e) {
                subscribedTenants.remove(tenantId);
                log.error("[MQTT] 订阅租户通配 Topic 失败: {}, error={}", topic, e.getMessage(), e);
                return;
            }
        }
        pendingTenants.remove(tenantId);

        // 持久化到 Redis
        persistTenantToRedis(tenantId);

        log.info("[MQTT] 租户 {} 通配订阅完成, 共 {} 个 Topic", tenantId, topics.size());
    }

    /**
     * 取消租户所有上行通配 Topic 的订阅
     */
    public void unsubscribeTenant(String tenantId) {
        if (!subscribedTenants.remove(tenantId)) {
            return;
        }
        Map<CommandType, String> topics = MQTTTopicBuilder.buildAllSubscribeTopics(tenantId, "+");
        for (String topic : topics.values()) {
            try {
                mqttClient.unsubscribe(topic);
                log.info("[MQTT] 已取消租户通配 Topic: {}", topic);
            } catch (Exception e) {
                log.error("[MQTT] 取消租户通配 Topic 失败: {}, error={}", topic, e.getMessage(), e);
            }
        }
        removeTenantFromRedis(tenantId);
    }

    // ==================== 定时安全网 ====================

    /**
     * 定时检查连接状态 & 重试（每 10 秒，作为事件机制的安全网）。
     * 主要处理场景：MqttReconnectedEvent 发布失败或未被处理时的兜底。
     */
    @Scheduled(fixedDelay = 10_000, initialDelay = 15_000)
    public void checkConnectionAndRetry() {
        boolean connected = mqttClient.isConnected();

        if (!connected) {
            lastKnownConnected = false;
            return;
        }

        // 检测到连接恢复（断开 → 连接 跳变）— 作为事件机制的兜底
        if (!lastKnownConnected) {
            lastKnownConnected = true;
            if (!subscribedTenants.isEmpty()) {
                log.info("[MQTT-SafetyNet] 检测到连接恢复，重新订阅全部租户, 租户数={}",
                        subscribedTenants.size());
                pendingTenants.addAll(subscribedTenants);
                subscribedTenants.clear();
            }
        }

        // 处理待订阅队列
        if (!pendingTenants.isEmpty()) {
            log.info("[MQTT-SafetyNet] 处理待订阅租户, 数量={}", pendingTenants.size());
            for (String tenantId : new HashSet<>(pendingTenants)) {
                subscribeTenant(tenantId);
            }
        }
    }

    // ==================== 消息处理 ====================

    /**
     * "up" Topic 统一处理器
     * /oivs/{tenantId}/+/up 同时承载设备订阅请求和通用上行数据，
     * 通过 payload 中是否包含 templateId 来区分
     */
    private void handleUpTopicMessage(String topic, MqttMessage message) {
        String payload = new String(message.getPayload());
        try {
            cn.hutool.json.JSONObject json = JSONUtil.parseObj(payload);
            if (json.containsKey("templateId")) {
                handleSubscribeRequest(topic, message);
                return;
            }
        } catch (Exception ignored) {
        }
        routeMessage(topic, message, CommandType.UP_GENERAL_DATA);
    }

    /**
     * 根据 msg_type 将消息路由到对应的 Redis Stream
     */
    private void routeMessage(String topic, MqttMessage message, CommandType type) {
        String payload = new String(message.getPayload());
        String tenantId = MQTTTopicBuilder.extractTenantId(topic);
        String deviceId = MQTTTopicBuilder.extractDeviceId(topic);
        EquipmentMQTTHeartbeatUplink uplink = JSONUtil.toBean(payload, EquipmentMQTTHeartbeatUplink.class);
        String msg_type = uplink.getMsg_type();

        log.info("[MQTT上行] 收到消息, tenant={}, device={}, type={}, topic={} , payload={}", tenantId, deviceId, type, topic, payload);

        String streamKey = switch (msg_type) {
            case "heartbeat"      -> RedisStreamConstants.STREAM_DEVICE_HEARTBEAT_UPLINK;
            case "state_snapshot" -> RedisStreamConstants.STREAM_DEVICE_STATE_UPLINK;
            case "uplink_data"    -> {
                yield switch (uplink.getData_type()) {
                    case "media_signal" -> RedisStreamConstants.STREAM_DEVICE_MEDIA_CTRL_UPLINK;
                    case "robot_pose"  -> RedisStreamConstants.STREAM_DEVICE_POSE_UPLINK;
                    default -> null;
                };
            }
            default -> null;
        };
        if (streamKey == null) {
            log.warn("[MQTT上行] 未知的 msg_type={}, 丢弃消息, topic={} , msg_type={}", type, topic, msg_type);
            return;
        }

        try {
            streamPublisher.publish(streamKey, deviceId, payload);
            log.debug("[MQTT上行] 已转发到 Redis Stream, stream={}, deviceId={}", streamKey, deviceId);
        } catch (Exception e) {
            log.error("[MQTT上行] 转发 Redis Stream 失败, deviceId={}, stream={}, error={}", deviceId, streamKey, e.getMessage(), e);
        }
    }

    /**
     * 处理设备订阅请求（来自 "up" Topic）
     * 设备首次上线时发送 JSON 格式的注册消息，message-engine 收到后：
     * 1. 解析 JSON 获取 tenantId / deviceId / templateId
     * 2. 将注册消息转发到 Redis Stream，通知上游微服务完成设备注册
     * （租户级通配订阅已覆盖该设备的所有上行 Topic，无需再单独订阅设备）
     */
    private void handleSubscribeRequest(String topic, MqttMessage message) {
        String payload = new String(message.getPayload());
        log.info("[MQTT上行] 收到设备订阅请求, topic={}, payload={}", topic, payload);

        try {
            DeviceSubscribeRequest request = JSONUtil.toBean(payload, DeviceSubscribeRequest.class);
            String deviceId = request.getDeviceId();
            String templateId = request.getTemplateId();
            String tenantId = MQTTTopicBuilder.extractTenantId(topic);
            request.setTenantId(tenantId);

            if (deviceId == null || deviceId.isBlank() || templateId == null || templateId.isBlank()) {
                log.warn("[MQTT上行] 设备订阅请求缺少 templateId 或 deviceId, payload={}", payload);
                return;
            }

            streamPublisher.publish(RedisStreamConstants.STREAM_DEVICE_SUBSCRIBE_UPLINK, tenantId, JSONUtil.toJsonStr(request));
            log.info("[MQTT上行] 设备订阅请求已转发到 Redis Stream, templateId={}, device={}", templateId, deviceId);
        } catch (Exception e) {
            log.error("[MQTT上行] 处理设备订阅请求失败, payload={}, error={}", payload, e.getMessage(), e);
        }
    }



    private void persistTenantToRedis(String tenantId) {
        try {
            redisTemplate.opsForSet().add(REDIS_KEY_SUBSCRIBED_TENANTS, tenantId);
            log.debug("[Redis] 已持久化租户订阅: {}", tenantId);
        } catch (Exception e) {
            log.warn("[Redis] 持久化租户订阅失败: {}, error={}", tenantId, e.getMessage());
        }
    }

    private void removeTenantFromRedis(String tenantId) {
        try {
            redisTemplate.opsForSet().remove(REDIS_KEY_SUBSCRIBED_TENANTS, tenantId);
            log.debug("[Redis] 已移除租户订阅: {}", tenantId);
        } catch (Exception e) {
            log.warn("[Redis] 移除租户订阅失败: {}, error={}", tenantId, e.getMessage());
        }
    }
}
