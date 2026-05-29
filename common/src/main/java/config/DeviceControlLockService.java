package config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * 设备控制权 Redis 分布式锁服务（全局共享）。
 * <p>
 * 保证同一台设备同一时刻只被一个控制端（前端 / 手持终端）操控。
 * <pre>
 *   Redis Key:  device:control-lock:{deviceId}
 *   Value:      {holderId}|{holderType}|{tenantId}|{timestamp}
 *   TTL:        30s（持有者每 10s 续期一次，断线自动过期）
 * </pre>
 *
 * <h3>使用方</h3>
 * <ul>
 *   <li>core-equipment — holderType = "web"，holderId = userId</li>
 *   <li>handheld-terminal — holderType = "terminal"，holderId = terminalId</li>
 * </ul>
 */
@Slf4j
@Component
public class DeviceControlLockService {

    private static final String KEY_PREFIX = "device:control-lock:";
    private static final Duration LOCK_TTL = Duration.ofSeconds(30);
    private static final Duration RENEW_INTERVAL = Duration.ofSeconds(10);

    /**
     * Lua: SETNX + PEXPIRE 原子获锁
     * KEYS[1] = lockKey, ARGV[1] = value, ARGV[2] = ttl millis
     * return 1=成功, 0=失败
     */
    private static final DefaultRedisScript<Long> ACQUIRE_SCRIPT;

    /**
     * Lua: 仅持有者可删锁（compare-and-delete）
     * KEYS[1] = lockKey, ARGV[1] = holderId
     * return 1=删除成功, 0=非持有者
     */
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT;

    /**
     * Lua: 仅持有者可续期（compare-and-expire）
     * KEYS[1] = lockKey, ARGV[1] = holderId, ARGV[2] = ttl millis
     * return 1=续期成功, 0=锁已不属于自己
     */
    private static final DefaultRedisScript<Long> RENEW_SCRIPT;

    static {
        ACQUIRE_SCRIPT = new DefaultRedisScript<>();
        ACQUIRE_SCRIPT.setScriptText(
                "if redis.call('setnx', KEYS[1], ARGV[1]) == 1 then " +
                "  redis.call('pexpire', KEYS[1], ARGV[2]) " +
                "  return 1 " +
                "else " +
                "  return 0 " +
                "end");
        ACQUIRE_SCRIPT.setResultType(Long.class);

        RELEASE_SCRIPT = new DefaultRedisScript<>();
        RELEASE_SCRIPT.setScriptText(
                "local val = redis.call('get', KEYS[1]) " +
                "if val == false then return 1 end " +
                "local holderId = val:match('^([^|]+)') " +
                "if holderId == ARGV[1] then " +
                "  redis.call('del', KEYS[1]) " +
                "  return 1 " +
                "else " +
                "  return 0 " +
                "end");
        RELEASE_SCRIPT.setResultType(Long.class);

        RENEW_SCRIPT = new DefaultRedisScript<>();
        RENEW_SCRIPT.setScriptText(
                "local val = redis.call('get', KEYS[1]) " +
                "if val == false then return 0 end " +
                "local holderId = val:match('^([^|]+)') " +
                "if holderId == ARGV[1] then " +
                "  redis.call('pexpire', KEYS[1], ARGV[2]) " +
                "  return 1 " +
                "else " +
                "  return 0 " +
                "end");
        RENEW_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate redisTemplate;
    private final TaskScheduler taskScheduler;

    /** deviceId → 续期定时任务（本进程持有锁时才有） */
    private final Map<String, ScheduledFuture<?>> renewTasks = new ConcurrentHashMap<>();

    public DeviceControlLockService(StringRedisTemplate redisTemplate, TaskScheduler taskScheduler) {
        this.redisTemplate = redisTemplate;
        this.taskScheduler = taskScheduler;
    }

    // ==================== 公开 API ====================

    /**
     * 尝试获取设备控制权。
     *
     * @param deviceId   设备 ID
     * @param holderId   持有者 ID（userId / terminalId）
     * @param holderType 持有者类型（"web" / "terminal"）
     * @param tenantId   租户 ID
     * @return 获锁结果
     */
    public LockResult tryAcquire(String deviceId, String holderId, String holderType, String tenantId) {
        String key = KEY_PREFIX + deviceId;
        String value = buildValue(holderId, holderType, tenantId);

        Long result = redisTemplate.execute(
                ACQUIRE_SCRIPT,
                Collections.singletonList(key),
                value,
                String.valueOf(LOCK_TTL.toMillis())
        );

        if (result != null && result == 1L) {
            // 获锁成功，启动续期
            startRenewTask(deviceId, holderId);
            log.info("[ControlLock] 获锁成功, deviceId={}, holder={}({})", deviceId, holderId, holderType);
            return LockResult.success();
        }

        // 获锁失败，读取当前持有者信息
        String currentValue = redisTemplate.opsForValue().get(key);
        if (currentValue != null) {
            String[] parts = currentValue.split("\\|", 4);
            if (parts.length >= 2) {
                String currentHolderId = parts[0];
                String currentHolderType = parts[1];

                // 如果是自己（重连），刷新 TTL
                if (currentHolderId.equals(holderId)) {
                    redisTemplate.expire(key, LOCK_TTL);
                    startRenewTask(deviceId, holderId);
                    log.info("[ControlLock] 重连续锁, deviceId={}, holder={}({})", deviceId, holderId, holderType);
                    return LockResult.success();
                }

                log.warn("[ControlLock] 获锁失败, deviceId={}, 被 {}({}) 占用", deviceId, currentHolderId, currentHolderType);
                return LockResult.fail(currentHolderId, currentHolderType);
            }
        }

        log.warn("[ControlLock] 获锁失败, deviceId={}, 原因未知", deviceId);
        return LockResult.fail("unknown", "unknown");
    }

    /**
     * 释放设备控制权（仅持有者可释放）。
     */
    public void release(String deviceId, String holderId) {
        stopRenewTask(deviceId);

        String key = KEY_PREFIX + deviceId;
        Long result = redisTemplate.execute(
                RELEASE_SCRIPT,
                Collections.singletonList(key),
                holderId
        );

        if (result != null && result == 1L) {
            log.info("[ControlLock] 释放成功, deviceId={}, holder={}", deviceId, holderId);
        } else {
            log.warn("[ControlLock] 释放跳过（非持有者或已过期）, deviceId={}, holder={}", deviceId, holderId);
        }
    }

    /**
     * 查询设备当前控制者。
     *
     * @return 持有者信息，无锁时返回 null
     */
    public LockInfo queryLock(String deviceId) {
        String key = KEY_PREFIX + deviceId;
        String value = redisTemplate.opsForValue().get(key);
        if (value == null) return null;

        String[] parts = value.split("\\|", 4);
        if (parts.length < 4) return null;

        return new LockInfo(parts[0], parts[1], parts[2], Long.parseLong(parts[3]));
    }

    // ==================== 内部方法 ====================

    private String buildValue(String holderId, String holderType, String tenantId) {
        return holderId + "|" + holderType + "|" + tenantId + "|" + System.currentTimeMillis();
    }

    private void startRenewTask(String deviceId, String holderId) {
        stopRenewTask(deviceId); // 先停旧的

        ScheduledFuture<?> future = taskScheduler.scheduleAtFixedRate(() -> {
            String key = KEY_PREFIX + deviceId;
            Long result = redisTemplate.execute(
                    RENEW_SCRIPT,
                    Collections.singletonList(key),
                    holderId,
                    String.valueOf(LOCK_TTL.toMillis())
            );
            if (result == null || result != 1L) {
                log.warn("[ControlLock] 续期失败（锁已丢失），deviceId={}, holder={}", deviceId, holderId);
                stopRenewTask(deviceId);
            }
        }, Instant.now().plusMillis(RENEW_INTERVAL.toMillis()), RENEW_INTERVAL);

        renewTasks.put(deviceId, future);
    }

    private void stopRenewTask(String deviceId) {
        ScheduledFuture<?> future = renewTasks.remove(deviceId);
        if (future != null && !future.isCancelled()) {
            future.cancel(false);
        }
    }

    // ==================== 结果类 ====================

    /**
     * 获锁结果
     */
    public record LockResult(boolean acquired, String currentHolderId, String currentHolderType) {
        public static LockResult success() {
            return new LockResult(true, null, null);
        }
        public static LockResult fail(String currentHolderId, String currentHolderType) {
            return new LockResult(false, currentHolderId, currentHolderType);
        }
    }

    /**
     * 锁信息
     */
    public record LockInfo(String holderId, String holderType, String tenantId, long since) {}
}

