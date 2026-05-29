package config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;

import jakarta.annotation.PostConstruct;

/**
 * Redis Stream 自动初始化配置。
 * <p>
 * 应用启动后，为所有 Stream 创建消费者组（幂等操作，MKSTREAM 语义）。
 * 同时定时裁剪所有 Stream，防止无限增长。
 */
@Slf4j
@Configuration
public class RedisStreamInitConfig {


    private final StringRedisTemplate streamRedisTemplate;

    public RedisStreamInitConfig(
            @Qualifier("streamRedisTemplate") StringRedisTemplate streamRedisTemplate) {
        this.streamRedisTemplate = streamRedisTemplate;
    }

    /**
     * 应用启动后初始化所有 Stream 的消费者组。
     * 使用 MKSTREAM 语义：Stream 不存在则自动创建。
     */
    @PostConstruct
    public void initStreams() {
        String[] groups = {
                RedisStreamConstants.GROUP_MESSAGE_ENGINE,
                RedisStreamConstants.GROUP_CORE_EQUIPMENT,
                RedisStreamConstants.GROUP_HANDHELD_TERMINAL,
                RedisStreamConstants.GROUP_PATH_PLANNING
        };

        for (String streamKey : RedisStreamConstants.ALL_STREAM_KEYS) {
            for (String group : groups) {
                try {
                    streamRedisTemplate.opsForStream().createGroup(streamKey, group);
                    log.info("[RedisStream] 消费者组创建成功: stream={}, group={}", streamKey, group);
                } catch (Exception e) {
                    // BUSYGROUP: 消费者组已存在，忽略
                    log.debug("[RedisStream] 消费者组已存在: stream={}, group={}", streamKey, group);
                }
            }
        }
        log.info("[RedisStream] 所有 Stream 和消费者组初始化完成");
    }

    /**
     * 定时裁剪所有 Stream，防止无限增长。
     * 每 60 秒执行一次，保留最近 STREAM_MAX_LEN 条消息。
     */
    @Scheduled(fixedRate = 60_000, initialDelay = 60_000)
    public void trimAllStreams() {
        for (String streamKey : RedisStreamConstants.ALL_STREAM_KEYS) {
            try {
                Long trimmed = streamRedisTemplate.opsForStream()
                        .trim(streamKey, RedisStreamConstants.STREAM_MAX_LEN);
                if (trimmed != null && trimmed > 0) {
                    log.debug("[RedisStream] Stream 裁剪完成: stream={}, 移除 {} 条旧消息", streamKey, trimmed);
                }
            } catch (Exception e) {
                log.warn("[RedisStream] Stream 裁剪失败: stream={}, error={}", streamKey, e.getMessage());
            }
        }
    }
}
