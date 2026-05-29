package com.ovis.cloud.equipment.service.keymapping;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovis.cloud.equipment.model.vo.KeyMappingVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * 键位映射 Redis 一级缓存（core-equipment 业务 DB 11）。
 * <p>
 * 读路径：先查缓存 → miss 后回源 PostgreSQL（device → tenant → preset），再回填；
 * 写路径：DB 写入成功后失效缓存（不再做写穿透，避免脏写）。
 * <p>
 * Key 设计：
 * <ul>
 *   <li>{@code keymap:device:{tenantId}:{deviceId}:{protocolVersion}}（主路径）</li>
 *   <li>{@code keymap:preset:{presetId}}（可选，启动加载默认预设时填充）</li>
 * </ul>
 */
@Slf4j
@Component
public class KeyMappingCacheRepository {

    private static final String DEVICE_KEY_PREFIX = "keymap:device:";
    private static final String PRESET_KEY_PREFIX = "keymap:preset:";
    private static final Duration TTL = Duration.ofHours(1);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public KeyMappingCacheRepository(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public KeyMappingVO getDevice(String tenantId, String deviceId, String protocolVersion) {
        String key = deviceKey(tenantId, deviceId, protocolVersion);
        String json = redisTemplate.opsForValue().get(key);
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, KeyMappingVO.class);
        } catch (JsonProcessingException e) {
            log.warn("[KeyMappingCache] 反序列化失败，丢弃缓存，key={}, err={}", key, e.getMessage());
            redisTemplate.delete(key);
            return null;
        }
    }

    public void putDevice(KeyMappingVO vo) {
        String key = deviceKey(vo.getTenantId(), vo.getDeviceId(), vo.getProtocolVersion());
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(vo), TTL);
        } catch (JsonProcessingException e) {
            log.warn("[KeyMappingCache] 序列化失败，跳过缓存写入，key={}, err={}", key, e.getMessage());
        }
    }

    public void evictDevice(String tenantId, String deviceId, String protocolVersion) {
        redisTemplate.delete(deviceKey(tenantId, deviceId, protocolVersion));
    }

    // ==================== preset 缓存（可选） ====================

    public String getPresetJson(String presetId) {
        return redisTemplate.opsForValue().get(PRESET_KEY_PREFIX + presetId);
    }

    public void putPresetJson(String presetId, String json) {
        redisTemplate.opsForValue().set(PRESET_KEY_PREFIX + presetId, json, TTL);
    }

    private static String deviceKey(String tenantId, String deviceId, String protocolVersion) {
        return DEVICE_KEY_PREFIX + tenantId + ":" + deviceId + ":" + protocolVersion;
    }
}
