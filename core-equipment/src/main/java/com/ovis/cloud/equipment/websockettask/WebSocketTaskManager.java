package com.ovis.cloud.equipment.websockettask;

import com.ovis.cloud.equipment.service.control.EquipmentControlServiceI;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 按设备隔离的定时推送管理器。
 * <p>
 * 每个 deviceId 拥有独立的 500ms 定时任务，向该设备的所有会话推送设备信息。
 * </p>
 */
@Slf4j
@Component
public class WebSocketTaskManager {

    private final TaskScheduler taskScheduler;
    private final WebSocketSessionManager sessionManager;
    private final EquipmentControlServiceI equipmentControlService;

    /** deviceId → 该设备的定时推送任务句柄 */
    private final Map<String, ScheduledFuture<?>> deviceTasks = new ConcurrentHashMap<>();

    /**
     * deviceId → 当前是否已有推送任务正在执行。
     * true 表示上一轮尚未完成，本轮直接跳过，避免同设备推送堆积。
     */
    private final Map<String, AtomicBoolean> devicePushInFlight = new ConcurrentHashMap<>();

    public WebSocketTaskManager(TaskScheduler taskScheduler,
                                WebSocketSessionManager sessionManager,
                                EquipmentControlServiceI equipmentControlService) {
        this.taskScheduler = taskScheduler;
        this.sessionManager = sessionManager;
        this.equipmentControlService = equipmentControlService;
    }

    /**
     * 为指定设备启动定时推送任务（每隔 500ms）
     */
    public synchronized void startTask(String deviceId) {
        ScheduledFuture<?> existing = deviceTasks.get(deviceId);
        if (existing == null || existing.isCancelled()) {
            devicePushInFlight.putIfAbsent(deviceId, new AtomicBoolean(false));
            Runnable task = () -> triggerDevicePush(deviceId);
            ScheduledFuture<?> future = taskScheduler
                    .scheduleAtFixedRate(task, Instant.now(), Duration.ofMillis(500));
            deviceTasks.put(deviceId, future);
            log.info("设备 {} 定时推送任务已启动", deviceId);
        }
    }

    /**
     * 停止指定设备的定时推送任务
     */
    public synchronized void stopTask(String deviceId) {
        ScheduledFuture<?> future = deviceTasks.remove(deviceId);
        if (future != null && !future.isCancelled()) {
            future.cancel(false);
            log.info("设备 {} 定时推送任务已停止", deviceId);
        }
        devicePushInFlight.remove(deviceId);
    }

    /**
     * 停止所有设备的定时推送任务
     */
    public synchronized void stopAll() {
        deviceTasks.forEach((deviceId, future) -> {
            if (future != null && !future.isCancelled()) {
                future.cancel(false);
                log.info("设备 {} 定时推送任务已停止（全局）", deviceId);
            }
        });
        deviceTasks.clear();
        devicePushInFlight.clear();
    }

    private void triggerDevicePush(String deviceId) {
        if (!sessionManager.hasOnlineSession(deviceId)) {
            return;
        }

        AtomicBoolean inFlight = devicePushInFlight.computeIfAbsent(deviceId, key -> new AtomicBoolean(false));
        if (!inFlight.compareAndSet(false, true)) {
            log.debug("跳过设备 {} 本轮推送：上一轮任务尚未完成", deviceId);
            return;
        }

        try {
            CompletableFuture<String> future = equipmentControlService.getDeviceInfo();
            if (future == null) {
                log.warn("设备 {} 推送失败：getDeviceInfo 返回 null", deviceId);
                inFlight.set(false);
                return;
            }

            future.whenComplete((deviceInfo, throwable) -> {
                try {
                    if (throwable != null) {
                        log.error("设备 {} 获取推送数据失败", deviceId, throwable);
                        return;
                    }

                    if (deviceInfo == null) {
                        log.warn("设备 {} 本轮推送返回空数据，已忽略", deviceId);
                        return;
                    }

                    if (!sessionManager.hasOnlineSession(deviceId)) {
                        log.debug("设备 {} 已无在线会话，忽略本轮推送结果", deviceId);
                        return;
                    }

                    sessionManager.sendText(deviceId, deviceInfo);
                } finally {
                    inFlight.set(false);
                }
            });
        } catch (Exception e) {
            inFlight.set(false);
            log.error("设备 {} 触发异步推送失败", deviceId, e);
        }
    }
}