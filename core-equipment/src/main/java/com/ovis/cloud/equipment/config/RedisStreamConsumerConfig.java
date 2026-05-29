package com.ovis.cloud.equipment.config;

import com.ovis.cloud.equipment.remote.stream.RedisStreamConsumerService;
import config.RedisStreamConstants;
import config.RedisStreamInitConfig;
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
 * core-equipment Redis Stream 消费端配置。
 * <p>
 * 注册所有 core-equipment 需要消费的 Stream：
 * <ul>
 *   <li>stream:device-subscribe-uplink - 设备注册上行</li>
 *   <li>stream:device-state-uplink - 设备状态上行</li>
 *   <li>stream:device-heartbeat-uplink - 设备心跳上行</li>
 *   <li>stream:device-media-ctrl-uplink - 设备媒体控制上行</li>
 * </ul>
 */
@Slf4j
@Configuration
public class RedisStreamConsumerConfig {

    @Value("${redis.stream.consumer-name:consumer-1}")
    private String consumerName;

    @Bean(initMethod = "start", destroyMethod = "stop")
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>>
    coreEquipmentListenerContainer(
            @Qualifier("streamRedisConnectionFactory") RedisConnectionFactory redisConnectionFactory,
            RedisStreamConsumerService consumerService,
            RedisStreamInitConfig initConfig /* 确保 Stream/消费者组先于容器启动 */) {

        var options = StreamMessageListenerContainer
                .StreamMessageListenerContainerOptions
                .builder()
                .pollTimeout(Duration.ofMillis(100))
                .batchSize(10)
                .errorHandler(t -> log.error("[RedisStream] core-equipment 消费异常: {}", t.getMessage(), t))
                .build();

        var container = StreamMessageListenerContainer.create(redisConnectionFactory, options);
        var consumer = Consumer.from(RedisStreamConstants.GROUP_CORE_EQUIPMENT, consumerName);

        // 1. 设备注册上行
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_DEVICE_SUBSCRIBE_UPLINK, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    if (payload != null) consumerService.onDeviceSubscribeUplink(payload);
                });

        // 2. 设备状态上行
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_DEVICE_STATE_UPLINK, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    if (payload != null) consumerService.onDeviceStatusChange(payload);
                });

        // 3. 设备心跳上行
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_DEVICE_HEARTBEAT_UPLINK, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    if (payload != null) consumerService.onDeviceHeartBeat(payload);
                });

        // 4. 设备媒体控制上行
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_DEVICE_MEDIA_CTRL_UPLINK, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String payload = fields.get("payload");
                    if (payload != null) consumerService.onDeviceMediaControl(payload);
                });

        log.info("[RedisStream] core-equipment 已注册 4 个 Stream 消费者, group={}, consumer={}",
                RedisStreamConstants.GROUP_CORE_EQUIPMENT, consumerName);

        return container;
    }
}

