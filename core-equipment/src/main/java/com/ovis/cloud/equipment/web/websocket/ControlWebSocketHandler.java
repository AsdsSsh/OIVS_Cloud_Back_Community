package com.ovis.cloud.equipment.web.websocket;

import com.ovis.cloud.equipment.config.WebSocketAuthInterceptor;
import com.ovis.cloud.equipment.remote.RemoteServiceClient;
import com.ovis.cloud.equipment.service.MoveCommandMetrics;
import com.ovis.cloud.equipment.websockettask.WebSocketSessionManager;
import com.ovis.cloud.equipment.websockettask.WebSocketTaskManager;
import com.ovis.cloud.equipment.websockettask.protocol.BinaryMessageRegistry;
import model.protocol.MoveCommandMapper;
import config.DeviceControlLockService;
import model.mqtt.command.move.MoveCommand;
import lombok.extern.slf4j.Slf4j;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.BinaryWebSocketHandler;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 二进制 WebSocket 控制端点（按租户 + 设备隔离，需鉴权）。
 * <p>
 * 前端连接地址：{@code ws://host:port/ce/control/{tenantId}/{deviceId}?token=jwt}
 * <br>
 * 鉴权：握手阶段由 {@link WebSocketAuthInterceptor} 校验 JWT，
 * 通过后 userId 写入 session attributes。
 * <br>
 * 协议版本 0x01
 * 消息格式：固定 6 字节二进制帧，见 {@link ControlMessage}。
 * </p>
 */
@Slf4j
@Component
public class ControlWebSocketHandler extends BinaryWebSocketHandler {

    private static final String CONTROL_PREFIX = "/ce/control/";


    private final WebSocketSessionManager webSocketSessionManager;
    private final WebSocketTaskManager webSocketTaskManager;
    private final RemoteServiceClient remoteServiceClient;
    private final DeviceControlLockService controlLockService;
    private final MoveCommandMetrics moveCommandMetrics;

    /**
     * 每个 session 关联的上下文信息
     */
    private record SessionContext(String tenantId, String deviceId, String userId) {}

    /** session.id → 上下文 */
    private final Map<String, SessionContext> sessionContextMap = new ConcurrentHashMap<>();

    public ControlWebSocketHandler(WebSocketSessionManager webSocketSessionManager,
                                   WebSocketTaskManager webSocketTaskManager,
                                   RemoteServiceClient remoteServiceClient,
                                   DeviceControlLockService controlLockService,
                                   MoveCommandMetrics moveCommandMetrics) {
        this.webSocketSessionManager = webSocketSessionManager;
        this.webSocketTaskManager = webSocketTaskManager;
        this.remoteServiceClient = remoteServiceClient;
        this.controlLockService = controlLockService;
        this.moveCommandMetrics = moveCommandMetrics;
    }

    // ==================== 生命周期 ====================

    @Override
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        // 从 URI 解析 tenantId / deviceId
        String[] ids = extractTenantAndDeviceId(session);
        if (ids == null) {
            log.warn("无法从 URI 中解析 tenantId/deviceId，关闭连接，session={}", session.getId());
            try { session.close(CloseStatus.BAD_DATA); } catch (Exception ignored) {}
            return;
        }
        String tenantId = ids[0];
        String deviceId = ids[1];

        // 从 session attributes 获取鉴权后的 userId
        String userId = (String) session.getAttributes().get(WebSocketAuthInterceptor.ATTR_USER_ID);

        // ====== 控制权互斥锁 ======
        DeviceControlLockService.LockResult lockResult =
                controlLockService.tryAcquire(deviceId, userId, "web", tenantId);
        if (!lockResult.acquired()) {
            log.warn("控制权被占用，deviceId={}，当前持有者={}({})，拒绝连接",
                    deviceId, lockResult.currentHolderId(), lockResult.currentHolderType());
            try {
                session.close(new CloseStatus(4001, "设备正被 "
                        + lockResult.currentHolderType() + ":" + lockResult.currentHolderId() + " 控制中"));
            } catch (Exception ignored) {}
            return;
        }

        // 记录上下文
        sessionContextMap.put(session.getId(), new SessionContext(tenantId, deviceId, userId));

        // 注册会话 & 启动推送
        boolean firstSession = webSocketSessionManager.addSession(deviceId, session);
        if (firstSession) {
//            webSocketTaskManager.startTask(deviceId);
            // 通知 message-engine 为该设备订阅 MQTT 上行 Topic
            remoteServiceClient.notifyDeviceSubscribe(tenantId, deviceId);
        }
        log.info("新连接建立，tenantId={}，deviceId={}，userId={}，session={}",
                tenantId, deviceId, userId, session.getId());
    }

    @Override
    protected void handleBinaryMessage(@NonNull WebSocketSession session, @NonNull BinaryMessage message) {
        long wsReceiveMs = System.currentTimeMillis(); // 性能埋点：收到二进制帧

        SessionContext ctx = sessionContextMap.get(session.getId());
        if (ctx == null) {
            log.warn("未知 session 发送消息，忽略，session={}", session.getId());
            return;
        }

        byte[] payload = message.getPayload().array();

        try {
            Object decoded = BinaryMessageRegistry.decode(payload);

            log.info("[CE Control] 收到控制帧：{}，deviceId={}，userId={}",
                    decoded, ctx.deviceId, ctx.userId);

            MoveCommand moveCommand = MoveCommandMapper.toMoveCommand(decoded, ctx.deviceId);
            log.info("[CE Control] 下发指令：deviceId={}，MoveCommand={}", ctx.deviceId, moveCommand);
            remoteServiceClient.sendMoveCommand(ctx.tenantId, ctx.deviceId, moveCommand, wsReceiveMs);
            // 性能埋点：Redis Stream produce 完成，记录 CE 内部处理耗时
            moveCommandMetrics.record(wsReceiveMs, System.currentTimeMillis());

        } catch (IllegalArgumentException e) {
            log.warn("二进制消息解析失败，deviceId={}，session={}，原因：{}",
                    ctx.deviceId, session.getId(), e.getMessage());
        }
    }

    @Override
    public void handleTransportError(@NonNull WebSocketSession session, @NonNull Throwable exception) throws Exception {
        SessionContext ctx = sessionContextMap.get(session.getId());
        String deviceId = ctx != null ? ctx.deviceId : "unknown";
        log.error("传输错误，deviceId={}，session={}，错误：{}", deviceId, session.getId(), exception.getMessage());
        session.close(CloseStatus.SERVER_ERROR);
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session, @NonNull CloseStatus status) {
        SessionContext ctx = sessionContextMap.remove(session.getId());
        if (ctx == null) return;

        boolean noSession = webSocketSessionManager.removeSession(ctx.deviceId, session);
        if (noSession) {
            // 最后一个会话断开 → 释放控制权锁
            controlLockService.release(ctx.deviceId, ctx.userId);
            webSocketTaskManager.stopTask(ctx.deviceId);
        }
        log.info("连接关闭，tenantId={}，deviceId={}，userId={}，session={}，状态={}",
                ctx.tenantId, ctx.deviceId, ctx.userId, session.getId(), status);
    }

    // ==================== 工具方法 ====================

    /**
     * 从 WebSocket URI 中提取 tenantId 和 deviceId。
     * URI 格式：/ce/control/{tenantId}/{deviceId}
     *
     * @return [tenantId, deviceId]，解析失败返回 null
     */
    private String[] extractTenantAndDeviceId(WebSocketSession session) {
        URI uri = session.getUri();
        if (uri == null) return null;

        String path = uri.getPath(); // e.g. "/control/tenant001/device123"
        if (path == null || !path.startsWith(CONTROL_PREFIX)) return null;

        // 去掉前缀后得到 "tenant001/device123"
        String remaining = path.substring(CONTROL_PREFIX.length());
        // 去掉尾部斜杠
        if (remaining.endsWith("/")) {
            remaining = remaining.substring(0, remaining.length() - 1);
        }

        String[] parts = remaining.split("/", 2);
        if (parts.length < 2 || parts[0].isEmpty() || parts[1].isEmpty()) {
            return null;
        }

        return new String[]{parts[0], parts[1]};
    }
}
