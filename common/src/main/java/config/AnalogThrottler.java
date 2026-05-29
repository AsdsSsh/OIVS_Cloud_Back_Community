package config;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 控制指令限流器（按设备隔离）。
 * <p>
 * 限制每台设备最多每 {@code intervalMs} 毫秒放行一条控制指令，
 * 包括方向键、摇杆、动作指令，避免高频发送导致 Redis Stream 堆积。
 */
public final class AnalogThrottler {

    private final long intervalMs;
    private final Map<String, Long> lastSendMap = new ConcurrentHashMap<>();

    public AnalogThrottler(long intervalMs) {
        this.intervalMs = intervalMs;
    }

    /**
     * @return true=放行, false=丢弃
     */
    public boolean shouldSend(String deviceId, int keyId) {
        long now = System.currentTimeMillis();
        Long last = lastSendMap.get(deviceId);
        if (last == null || now - last >= intervalMs) {
            lastSendMap.put(deviceId, now);
            return true;
        }
        return false;
    }

    public void remove(String deviceId) {
        lastSendMap.remove(deviceId);
    }
}

