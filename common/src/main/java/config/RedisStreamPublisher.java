package config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 通用 Redis Stream 发布者。
 * <p>
 * 所有微服务间消息均通过此组件写入 Redis Stream。
 */
@Slf4j
@Component
public class RedisStreamPublisher {

    private final StringRedisTemplate streamRedisTemplate;

    public RedisStreamPublisher(
            @Qualifier("streamRedisTemplate") StringRedisTemplate streamRedisTemplate) {
        this.streamRedisTemplate = streamRedisTemplate;
    }

    /**
     * 发布消息到指定 Stream（无 key）。
     *
     * @param streamKey Redis Stream key
     * @param payload   消息内容（JSON 字符串）
     */
    public void publish(String streamKey, String payload) {
        publish(streamKey, null, payload);
    }

    /**
     * 发布消息到指定 Stream（带 key，用于 WebRTC 等需要 targetId 的场景）。
     *
     * @param streamKey   Redis Stream key
     * @param messageKey  消息 key（如 deviceId / targetId），存储为 _key 字段
     * @param payload     消息内容（JSON 字符串）
     */
    public void publish(String streamKey, String messageKey, String payload) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (messageKey != null && !messageKey.isBlank()) {
            fields.put("_key", messageKey);
        }
        fields.put("payload", payload);

        StringRecord record = StreamRecords.string(fields).withStreamKey(streamKey);

        try {
            streamRedisTemplate.opsForStream().add(record);
            log.debug("[RedisStream] XADD 成功, stream={}, key={}", streamKey, messageKey);
        } catch (Exception e) {
            log.error("[RedisStream] XADD 失败, stream={}, key={}, error={}",
                    streamKey, messageKey, e.getMessage(), e);
        }
    }

    /**
     * 发布原始 StringRecord（用于运控指令等需要自定义字段的场景）。
     */
    public void publishRaw(StringRecord record) {
        try {
            streamRedisTemplate.opsForStream().add(record);
            log.debug("[RedisStream] XADD 原始记录成功, stream={}", record.getStream());
        } catch (Exception e) {
            log.error("[RedisStream] XADD 原始记录失败, stream={}, error={}",
                    record.getStream(), e.getMessage(), e);
        }
    }
}
