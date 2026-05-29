package com.ovis.cloud.messageengine.config;

import config.RedisStreamConstants;
import config.RedisStreamInitConfig;
import com.ovis.cloud.messageengine.service.CommandConsumerService;
import com.ovis.cloud.messageengine.service.MoveCommandStreamConsumer;
import com.ovis.cloud.messageengine.service.MqttUpstreamListener;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;

import java.time.Duration;
import java.util.Map;

/**
 * message-engine Redis Stream 消费端配置。
 * <p>
 * 注册所有 message-engine 需要消费的 Stream：
 * <ul>
 *   <li>stream:move-cmd - 运控指令</li>
 *   <li>stream:tenant-subscribe-request - 租户订阅通知</li>
 *   <li>stream:device-subscribe-request - 设备订阅通知</li>
 *   <li>stream:device-command-request - 设备指令下发</li>
 *   <li>stream:webrtc-signal - WebRTC 信令</li>
 * </ul>
 */
@Slf4j
@Configuration
public class RedisStreamConsumerConfig {

    @Value("${redis.stream.consumer-name:consumer-1}")
    private String consumerName;

    @Bean(initMethod = "start", destroyMethod = "stop")
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>>
    messageEngineListenerContainer(
            @Qualifier("streamRedisConnectionFactory") RedisConnectionFactory redisConnectionFactory,
            MoveCommandStreamConsumer moveCommandStreamConsumer,
            MqttUpstreamListener mqttUpstreamListener,
            CommandConsumerService commandConsumerService,
            RedisStreamInitConfig initConfig /* 确保 Stream/消费者组先于容器启动 */) {

        var options = StreamMessageListenerContainer
                .StreamMessageListenerContainerOptions
                .builder()
                .pollTimeout(Duration.ofMillis(50))
                .batchSize(10)
                .errorHandler(t -> log.error("[RedisStream] 消费异常: {}", t.getMessage(), t))
                .build();

        var container = StreamMessageListenerContainer.create(redisConnectionFactory, options);
        var consumer = Consumer.from(RedisStreamConstants.GROUP_MESSAGE_ENGINE, consumerName);

        // 1. 运控指令
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_MOVE_CMD, ReadOffset.lastConsumed()),
                moveCommandStreamConsumer);

        // 2. 租户订阅通知
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_TENANT_SUBSCRIBE_REQUEST, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    if (payload != null) mqttUpstreamListener.onTenantSubscribeRequest(payload);
                });

        // 3. 设备订阅通知
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_DEVICE_SUBSCRIBE_REQUEST, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    if (payload != null) mqttUpstreamListener.onDeviceSubscribeRequest(payload);
                });

        // 4. 设备指令下发
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_DEVICE_COMMAND_REQUEST, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    if (payload != null) commandConsumerService.onDeviceCommandRequest(payload);
                });

        // 5. WebRTC 信令
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_WEBRTC_SIGNAL, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    String targetId = fields.get("_key");
                    if (payload != null && targetId != null) {
                        commandConsumerService.onSignalCommandRequest(payload, targetId);
                    }
                });

        // 6. 路径规划元数据派发
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_PATH_PLAN_METADATA, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    String taskId = fields.get("_key");
                    if (payload != null) {
                        commandConsumerService.onPathPlanMetadataRequest(payload, taskId);
                    }
                });

        log.info("[RedisStream] message-engine 已注册 6 个 Stream 消费者, group={}, consumer={}",
                RedisStreamConstants.GROUP_MESSAGE_ENGINE, consumerName);

        return container;
    }
}
