package com.ovis.cloud.messageengine.config;

import com.ovis.cloud.messageengine.event.MqttReconnectedEvent;
import config.RedisStreamConstants;
import config.RedisStreamPublisher;
import lombok.extern.slf4j.Slf4j;
import model.constants.builder.MQTTTopicBuilder;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MqttDefaultFilePersistence;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

import java.io.File;

/**
 * MQTT 客户端配置
 * <ol>
 *   <li>使用固定 clientId + cleanSession=false，broker 在断连期间保留订阅和 QoS 1/2 消息</li>
 *   <li>使用 {@link MqttDefaultFilePersistence} 持久化在途 QoS 1/2 消息，防止进程重启丢失</li>
 *   <li>连接恢复后通过 Spring 事件 {@link MqttReconnectedEvent} 立即通知上行监听器重新注册回调</li>
 *   <li>全局 {@code messageArrived} 作为兜底：在回调注册完成前收到的消息直接转发到 Redis Stream</li>
 * </ol>
 */
@Slf4j
@Configuration
public class MqttConfig {

    @Value("${mqtt.broker.url:tcp://localhost:1883}")
    private String brokerUrl;

    @Value("${mqtt.broker.client-id:message-engine}")
    private String clientId;

    @Value("${mqtt.broker.username:}")
    private String username;

    @Value("${mqtt.broker.password:}")
    private String password;

    @Value("${mqtt.broker.keep-alive-interval:60}")
    private int keepAliveInterval;

    @Value("${mqtt.broker.connection-timeout:30}")
    private int connectionTimeout;

    @Value("${mqtt.broker.persistence-dir:./mqtt-persistence}")
    private String persistenceDir;

    private final ApplicationEventPublisher eventPublisher;
    private final RedisStreamPublisher streamPublisher;

    /** 缓存客户端实例，供定时重连使用 */
    private volatile MqttClient mqttClientInstance;

    /** 缓存连接参数，供定时重连使用 */
    private volatile MqttConnectOptions connectOptions;

    /** 是否曾成功连接过；成功后交由 Paho automaticReconnect 托管，定时任务不再干预 */
    private volatile boolean everConnected = false;

    public MqttConfig(ApplicationEventPublisher eventPublisher,
                      RedisStreamPublisher streamPublisher) {
        this.eventPublisher = eventPublisher;
        this.streamPublisher = streamPublisher;
    }

    @Bean
    public IMqttClient mqttClient() {
        connectOptions = getMqttConnectOptions();

        // —— 固定 clientId，配合 cleanSession=false 让 broker 保留会话 —__
        // 如需多实例部署，请在配置文件中为每个实例设置不同的 client-id
        String fixedClientId = clientId;

        // —— 使用文件持久化，保留在途 QoS 1/2 消息 —__
        File dir = new File(persistenceDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        MqttDefaultFilePersistence filePersistence = new MqttDefaultFilePersistence(dir.getAbsolutePath());

        // —— 始终只创建一个客户端实例 —__
        MqttClient client;
        try {
            client = new MqttClient(brokerUrl, fixedClientId, filePersistence);
        } catch (MqttException e) {
            throw new RuntimeException("无法创建 MQTT 客户端实例", e);
        }
        mqttClientInstance = client;

        // —— 连接生命周期回调 —__
        client.setCallback(new MqttCallbackExtended() {
            @Override
            public void connectComplete(boolean reconnect, String serverURI) {
                everConnected = true;
                log.info("[MQTT] {}, broker={}", reconnect ? "自动重连成功" : "连接完成", serverURI);
                // ★ 立即通知上行监听器重新注册回调，不再等 5 秒定时轮询
                try {
                    eventPublisher.publishEvent(new MqttReconnectedEvent(this, reconnect));
                } catch (Exception e) {
                    log.warn("[MQTT] 发布重连事件失败 (应用可能尚未就绪): {}", e.getMessage());
                }
            }

            @Override
            public void connectionLost(Throwable cause) {
                log.warn("[MQTT] 连接断开! cause={}", cause.getMessage(), cause);
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                // ★ 兜底路由：在 per-topic listener 注册完成前，
                //   cleanSession=false 场景下 broker 推送的排队消息会到达这里
                fallbackRouteMessage(topic, message);
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken token) { }
        });

        // —— 尝试初始连接 —__
        try {
            client.connect(connectOptions);
            log.info("MQTT 客户端连接成功, broker={}, clientId={}", brokerUrl, fixedClientId);
        } catch (MqttException e) {
            log.warn("MQTT 客户端连接失败, broker={}, error={}. 将通过定时任务重连。", brokerUrl, e.getMessage());
        }

        return client;
    }

    /**
     * 定时重试 <b>仅用于初始连接从未成功的场景</b>。
     * 初始连接成功后 Paho 的 automaticReconnect 会自动维护后续断线重连。
     */
    @Scheduled(fixedDelay = 10_000, initialDelay = 5_000)
    public void reconnectIfNeeded() {
        if (everConnected) {
            return;
        }
        if (mqttClientInstance == null || connectOptions == null) {
            return;
        }
        if (mqttClientInstance.isConnected()) {
            everConnected = true;
            return;
        }
        try {
            mqttClientInstance.connect(connectOptions);
            log.info("[MQTT] 初始连接重试成功, broker={}", brokerUrl);
        } catch (Exception e) {
            log.warn("[MQTT] 初始连接重试失败, broker={}, error={}. 将继续重试...", brokerUrl, e.getMessage());
        }
    }

    private @NonNull MqttConnectOptions getMqttConnectOptions() {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setKeepAliveInterval(keepAliveInterval);
        options.setConnectionTimeout(connectionTimeout);
        // ★ cleanSession=false → broker 在断连期间保留订阅和 QoS 1/2 消息
        options.setCleanSession(false);
        options.setAutomaticReconnect(true);

        if (username != null && !username.isBlank()) {
            options.setUserName(username);
        }
        if (password != null && !password.isBlank()) {
            options.setPassword(password.toCharArray());
        }
        return options;
    }

    /**
     * 兜底消息路由：根据 topic 后缀直接转发到 Redis Stream，避免消息丢失。
     */
    private void fallbackRouteMessage(String topic, MqttMessage message) {
        if (topic == null || topic.isEmpty()) return;

        String suffix = MQTTTopicBuilder.extractCommandSuffix(topic);
        String deviceId = MQTTTopicBuilder.extractDeviceId(topic);

        String streamKey = switch (suffix) {
            case "up"        -> RedisStreamConstants.STREAM_DEVICE_GENERAL_DATA_UPLINK;
            case "heartbeat" -> RedisStreamConstants.STREAM_DEVICE_HEARTBEAT_UPLINK;
            case "state"     -> RedisStreamConstants.STREAM_DEVICE_STATE_UPLINK;
            case "subscribe" -> RedisStreamConstants.STREAM_DEVICE_SUBSCRIBE_UPLINK;
            default          -> null;
        };

        if (streamKey == null) {
            log.debug("[MQTT-Fallback] 忽略非上行消息, topic={}", topic);
            return;
        }

        try {
            String payload = new String(message.getPayload());
            streamPublisher.publish(streamKey, deviceId, payload);
            log.info("[MQTT-Fallback] 兜底路由成功, topic={}, stream={}, deviceId={}", topic, streamKey, deviceId);
        } catch (Exception e) {
            log.error("[MQTT-Fallback] 兜底路由失败, topic={}, error={}", topic, e.getMessage(), e);
        }
    }
}
