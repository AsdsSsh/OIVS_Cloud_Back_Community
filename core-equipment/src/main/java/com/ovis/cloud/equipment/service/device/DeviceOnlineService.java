package com.ovis.cloud.equipment.service.device;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 设备在线状态 Redis 服务（松耦合）
 * <p>
 * Redis Key 设计:
 * <ul>
 *   <li>device:online:{deviceId}  —— 值为最后心跳时间戳(epoch millis)，TTL = 心跳超时阈值</li>
 * </ul>
 * 如果 Key 存在 → 设备在线；Key 过期/不存在 → 设备离线。
 * <p>
 * 由 Redis Stream 心跳 / 状态快照消费者在收到上行消息时调用 {@link #markOnline(String)}，
 * 查询设备信息时通过 {@link #isOnline(String)} 读取在线状态。
 */
@Slf4j
@Service
public class DeviceOnlineService {

    private static final String KEY_PREFIX = "device:online:";
    private static final String CAMERA_KEY_PREFIX = "device:cameras:";
    private static final String STATUS_KEY_PREFIX = "device:status:";

    /**
     * 设备在线判定超时：如果超过此时间没有收到心跳/状态上报，自动视为离线。
     * 建议设为设备心跳间隔的 3 倍左右，例如心跳 30s → 超时 90s。
     */
    private static final Duration ONLINE_TTL = Duration.ofSeconds(90);

    /** 摄像头列表缓存 TTL：与在线状态保持一致，设备离线后自动过期 */
    private static final Duration CAMERA_TTL = Duration.ofSeconds(90);

    private final StringRedisTemplate redisTemplate;

    public DeviceOnlineService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 标记设备在线（刷新 TTL）
     *
     * @param deviceId 设备ID（即实例名称 / MQTT device_id）
     */
    public void markOnline(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) return;
        String key = KEY_PREFIX + deviceId;
        String now = String.valueOf(Instant.now().toEpochMilli());
        redisTemplate.opsForValue().set(key, now, ONLINE_TTL);
        log.debug("[DeviceOnline] 标记在线: deviceId={}, ttl={}s", deviceId, ONLINE_TTL.getSeconds());
    }

    /**
     * 标记设备离线（立即删除 Key）
     */
    public void markOffline(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) return;
        redisTemplate.delete(KEY_PREFIX + deviceId);
        log.debug("[DeviceOnline] 标记离线: deviceId={}", deviceId);
    }

    /**
     * 判断设备是否在线
     */
    public boolean isOnline(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) return false;
        return redisTemplate.hasKey(KEY_PREFIX + deviceId);
    }

    /**
     * 获取设备最后上线时间戳 (epoch millis)
     *
     * @return 时间戳字符串；离线返回 null
     */
    public String getLastOnlineTimestamp(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) return null;
        return redisTemplate.opsForValue().get(KEY_PREFIX + deviceId);
    }

    /**
     * 批量判断设备是否在线
     *
     * @param deviceNames 设备名称列表（对应实例 name 字段，即 MQTT device_id）
     * @return deviceName → online 的映射
     */
    public Map<String, Boolean> batchIsOnline(List<String> deviceNames) {
        if (deviceNames == null || deviceNames.isEmpty()) return Collections.emptyMap();

        List<String> keys = deviceNames.stream()
                .map(name -> KEY_PREFIX + name)
                .collect(Collectors.toList());

        log.info("[DeviceOnline] batchIsOnline 查询: deviceNames={}, keys={}", deviceNames, keys);

        // 使用 multiGet 批量查询，减少网络往返
        List<String> values = redisTemplate.opsForValue().multiGet(keys);

        log.info("[DeviceOnline] batchIsOnline multiGet 结果: values={}", values);

        Map<String, Boolean> result = new HashMap<>(deviceNames.size());
        for (int i = 0; i < deviceNames.size(); i++) {
            boolean online = values != null && values.get(i) != null;
            result.put(deviceNames.get(i), online);
            log.info("[DeviceOnline] 设备 [{}] -> key=[{}], value=[{}], online={}",
                    deviceNames.get(i), keys.get(i),
                    (values != null ? values.get(i) : "null"), online);
        }
        return result;
    }

    // ==================== 设备状态（warning / error） ====================

    /**
     * 设置设备告警/错误状态（存入 Redis，无 TTL，需手动清除）
     *
     * @param deviceId 设备ID
     * @param status   状态值：warning / error
     */
    public void setDeviceStatus(String deviceId, String status) {
        if (deviceId == null || deviceId.isBlank() || status == null) return;
        String key = STATUS_KEY_PREFIX + deviceId;
        redisTemplate.opsForValue().set(key, status);
        log.debug("[DeviceOnline] 设置设备状态: deviceId={}, status={}", deviceId, status);
    }

    /**
     * 清除设备告警/错误状态（恢复正常后调用）
     */
    public void clearDeviceStatus(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) return;
        redisTemplate.delete(STATUS_KEY_PREFIX + deviceId);
        log.debug("[DeviceOnline] 清除设备状态: deviceId={}", deviceId);
    }

    /**
     * 获取设备告警/错误状态
     *
     * @return "warning" / "error"；无告警返回 null
     */
    public String getDeviceStatus(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) return null;
        return redisTemplate.opsForValue().get(STATUS_KEY_PREFIX + deviceId);
    }

    /**
     * 批量获取设备告警/错误状态
     *
     * @param deviceNames 设备名称列表
     * @return deviceName → status（"warning" / "error"），无状态的 key 映射为 null
     */
    public Map<String, String> batchGetDeviceStatus(List<String> deviceNames) {
        if (deviceNames == null || deviceNames.isEmpty()) return Collections.emptyMap();

        List<String> keys = deviceNames.stream()
                .map(name -> STATUS_KEY_PREFIX + name)
                .collect(Collectors.toList());

        List<String> values = redisTemplate.opsForValue().multiGet(keys);

        Map<String, String> result = new HashMap<>(deviceNames.size());
        for (int i = 0; i < deviceNames.size(); i++) {
            result.put(deviceNames.get(i), values != null ? values.get(i) : null);
        }
        return result;
    }

    /**
     * 解析设备完整状态（综合在线状态 + 告警/错误状态）
     * 优先级：error > warning > online > offline
     *
     * @param deviceId 设备ID
     * @return 完整状态字符串
     */
    public String resolveFullStatus(String deviceId) {
        String alertStatus = getDeviceStatus(deviceId);
        if ("error".equals(alertStatus)) return "error";
        if ("warning".equals(alertStatus)) return "warning";
        return isOnline(deviceId) ? "online" : "offline";
    }

    // ==================== 设备摄像头通道列表 ====================

    /**
     * 保存设备摄像头通道列表（JSON 字符串形式），与在线状态同 TTL
     *
     * @param deviceId   设备ID
     * @param channelIds 摄像头 channel_id 列表
     */
    public void saveCameraChannels(String deviceId, List<String> channelIds) {
        if (deviceId == null || deviceId.isBlank() || channelIds == null) return;
        String key = CAMERA_KEY_PREFIX + deviceId;
        String json = String.join(",", channelIds);
        redisTemplate.opsForValue().set(key, json, CAMERA_TTL);
        log.debug("[DeviceOnline] 保存摄像头通道: deviceId={}, channels={}", deviceId, channelIds);
    }

    /**
     * 获取设备摄像头通道列表
     *
     * @return channel_id 列表；离线或未上报时返回空列表
     */
    public List<String> getCameraChannels(String deviceId) {
        if (deviceId == null || deviceId.isBlank()) return Collections.emptyList();
        String val = redisTemplate.opsForValue().get(CAMERA_KEY_PREFIX + deviceId);
        if (val == null || val.isBlank()) return Collections.emptyList();
        return Arrays.asList(val.split(","));
    }

    /**
     * 批量获取设备摄像头通道列表
     *
     * @param deviceNames 设备名称列表
     * @return deviceName → channel_id 列表
     */
    public Map<String, List<String>> batchGetCameraChannels(List<String> deviceNames) {
        if (deviceNames == null || deviceNames.isEmpty()) return Collections.emptyMap();

        List<String> keys = deviceNames.stream()
                .map(name -> CAMERA_KEY_PREFIX + name)
                .collect(Collectors.toList());

        List<String> values = redisTemplate.opsForValue().multiGet(keys);

        Map<String, List<String>> result = new HashMap<>(deviceNames.size());
        for (int i = 0; i < deviceNames.size(); i++) {
            String val = (values != null) ? values.get(i) : null;
            if (val != null && !val.isBlank()) {
                result.put(deviceNames.get(i), Arrays.asList(val.split(",")));
            } else {
                result.put(deviceNames.get(i), Collections.emptyList());
            }
        }
        return result;
    }
}

