package com.ovis.cloud.pathplanning.config;

import com.ovis.cloud.pathplanning.remote.stream.RedisStreamConsumerService;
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
 * path-planning Redis Stream 消费端配置。
 * <p>
 * 注册所有 path-planning 需要消费的 Stream：
 * <ul>
 *   <li>stream:device-subscribe-uplink - 设备注册上行</li>
 *   <li>stream:device-pose-uplink - 设备状态上行</li>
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
        log.info("[RedisStream] 初始化 path-planning Stream 消费容器 consumer={}, initConfig={}",
                consumerName, initConfig.getClass().getSimpleName());

        var options = StreamMessageListenerContainer
                .StreamMessageListenerContainerOptions
                .builder()
                .pollTimeout(Duration.ofMillis(100))
                .batchSize(10)
                .errorHandler(t -> log.error("[RedisStream] path-planning 消费异常: {}", t.getMessage(), t))
                .build();

        var container = StreamMessageListenerContainer.create(redisConnectionFactory, options);
        var consumer = Consumer.from(RedisStreamConstants.GROUP_PATH_PLANNING, consumerName);

        // 1. 设备robot_pose state 上行
        container.receiveAutoAck(consumer,
                StreamOffset.create(RedisStreamConstants.STREAM_DEVICE_POSE_UPLINK, ReadOffset.lastConsumed()),
                msg -> {
                    Map<String, String> fields = msg.getValue();
                    String deviceId = fields.get("_key");
                    String payload = fields.get("payload") == null ?
                            fields.get("payload_json") : fields.get("payload");

                    if (payload == null || payload.isBlank()) {
                        log.warn("[RedisStream] 忽略空设备状态消息 recordId={}, deviceId={}", msg.getId(), deviceId);
                        return;
                    }

                    log.info("[RedisStream] 收到设备状态上行 recordId={}, deviceId={}", msg.getId(), deviceId);
                    consumerService.saveMessageToRedis(deviceId , payload);
                });


        log.info("[RedisStream] path-planning 已注册设备状态 Stream 消费者, stream={}, group={}, consumer={}",
                RedisStreamConstants.STREAM_DEVICE_POSE_UPLINK,
                RedisStreamConstants.GROUP_PATH_PLANNING, consumerName);

        return container;
    }
}


