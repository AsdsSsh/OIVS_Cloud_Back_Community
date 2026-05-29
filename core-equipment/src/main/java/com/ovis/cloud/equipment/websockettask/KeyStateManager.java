package com.ovis.cloud.equipment.websockettask;

import model.protocol.ControlMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.*;

/**
 * 按设备隔离的按键状态管理器。
 * <p>
 * 以 "deviceId:keyId" 为复合键维护每个按键的按下状态，
 * 超过最大持续时间（默认 10 秒）未释放时自动复位。
 * </p>
 */
@Slf4j
@Component
public class KeyStateManager {

    /** 按键最大按下持续时间（秒），超过后自动释放 */
    private static final long MAX_PRESS_DURATION_SECONDS = 10;

    /**
     * 按键超时回调接口。
     */
    @FunctionalInterface
    public interface KeyTimeoutCallback {
        void onAutoRelease(String deviceId, int keyId);
    }

    /**
     * 复合键 "deviceId:keyId" → 超时取消句柄。
     */
    private final Map<String, ScheduledFuture<?>> pressedKeys = new ConcurrentHashMap<>();

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "key-timeout-scheduler");
                t.setDaemon(true);
                return t;
            });

    // ==================== 核心方法 ====================

    /**
     * 处理按键事件（按设备隔离）。
     */
    public void handleEvent(String deviceId, ControlMessage msg, KeyTimeoutCallback callback) {
        int keyId = msg.getKeyId();
        int eventType = msg.getEventType();

        if (eventType == ControlMessage.EVENT_PRESS) {
            onKeyPress(deviceId, keyId, callback);
        } else if (eventType == ControlMessage.EVENT_RELEASE) {
            onKeyRelease(deviceId, keyId);
        }
    }

    private void onKeyPress(String deviceId, int keyId, KeyTimeoutCallback callback) {
        String compositeKey = compositeKey(deviceId, keyId);
        cancelTimeout(compositeKey);

        ScheduledFuture<?> future = scheduler.schedule(() -> {
            pressedKeys.remove(compositeKey);
            log.warn("设备 {} 按键 {} 超过 {}s 未释放，自动复位", deviceId, keyId, MAX_PRESS_DURATION_SECONDS);
            if (callback != null) {
                try {
                    callback.onAutoRelease(deviceId, keyId);
                } catch (Exception e) {
                    log.error("设备 {} 按键 {} 自动释放回调异常", deviceId, keyId, e);
                }
            }
        }, MAX_PRESS_DURATION_SECONDS, TimeUnit.SECONDS);

        pressedKeys.put(compositeKey, future);
        log.debug("设备 {} 按键 {} 按下，已启动 {}s 超时计时器", deviceId, keyId, MAX_PRESS_DURATION_SECONDS);
    }

    private void onKeyRelease(String deviceId, int keyId) {
        cancelTimeout(compositeKey(deviceId, keyId));
        log.debug("设备 {} 按键 {} 正常释放", deviceId, keyId);
    }

    private void cancelTimeout(String compositeKey) {
        ScheduledFuture<?> existing = pressedKeys.remove(compositeKey);
        if (existing != null) {
            existing.cancel(false);
        }
    }

    // ==================== 辅助方法 ====================

    /**
     * 检查指定设备的某按键是否处于按下状态。
     */
    public boolean isKeyPressed(String deviceId, int keyId) {
        return pressedKeys.containsKey(compositeKey(deviceId, keyId));
    }

    /**
     * 释放指定设备的所有按键（设备离线时调用）。
     */
    public void releaseAllForDevice(String deviceId, KeyTimeoutCallback callback) {
        String prefix = deviceId + ":";
        for (String key : pressedKeys.keySet()) {
            if (key.startsWith(prefix)) {
                ScheduledFuture<?> future = pressedKeys.remove(key);
                if (future != null) future.cancel(false);

                int keyId = Integer.parseInt(key.substring(prefix.length()));
                log.info("设备 {} 批量释放：按键 {} 复位", deviceId, keyId);
                if (callback != null) {
                    try {
                        callback.onAutoRelease(deviceId, keyId);
                    } catch (Exception e) {
                        log.error("设备 {} 按键 {} 批量释放回调异常", deviceId, keyId, e);
                    }
                }
            }
        }
    }

    /**
     * 释放所有设备的所有按键（应用关闭时调用）。
     */
    public void releaseAll(KeyTimeoutCallback callback) {
        for (String key : pressedKeys.keySet()) {
            ScheduledFuture<?> future = pressedKeys.remove(key);
            if (future != null) future.cancel(false);

            String[] parts = key.split(":", 2);
            String deviceId = parts[0];
            int keyId = Integer.parseInt(parts[1]);
            log.info("全局释放：设备 {} 按键 {} 复位", deviceId, keyId);
            if (callback != null) {
                try {
                    callback.onAutoRelease(deviceId, keyId);
                } catch (Exception e) {
                    log.error("设备 {} 按键 {} 释放回调异常", deviceId, keyId, e);
                }
            }
        }
    }

    public void shutdown() {
        scheduler.shutdownNow();
    }

    private static String compositeKey(String deviceId, int keyId) {
        return deviceId + ":" + keyId;
    }
}

