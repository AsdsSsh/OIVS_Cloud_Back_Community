package com.ovis.cloud.equipment.web.websocket;


import cn.hutool.json.JSONUtil;
import model.webrtcmessage.WebRTCFromOutsideMessage;
import model.webrtcmessage.WebRTCToMessage;
import com.ovis.cloud.equipment.remote.RemoteServiceClient;
import com.ovis.cloud.equipment.websockettask.SignalingSessionManager;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;


/**
 * WebRTC 信令 WebSocket 处理器 —— 仅前端（管理端/浏览器）通过 WebSocket 连接。
 * <p>
 * 设备端不再使用 WebSocket，而是通过 MQTT 进行信令交换：
 * <pre>
 *   前端 ──(WS Text)──▸ core-equipment ──(Redis Stream)──▸ message-engine ──(MQTT media_ctrl)──▸ 设备
 *   前端 ◂──(WS Text)── core-equipment ◂──(Redis Stream)── message-engine ◂──(MQTT uplink_data)── 设备
 * </pre>
 *
 * 连接路径: {@code ws://host:port/ce/signaling/{tenantId}/{deviceId}?token=jwt}
 * <br>
 * 使用独立的 {@link SignalingSessionManager} 管理信令会话。
 */
@Slf4j
@Component
public class WebRTCSignalWebSocketHandler extends TextWebSocketHandler {

    private static final String WEBRTC_PREFIX = "/ce/signaling/";
    private static final String DEFAULT_CHANNEL_ID = "cyberdog_main";

    /**
     * 每个 session 关联的上下文信息
     */
    private record SessionContext(
            String tenantId,
            String deviceId
    ) {}

    /** session.id → 上下文 */
    private final Map<String, SessionContext> sessionContextMap = new ConcurrentHashMap<>();

    /** 信令专用会话管理器（与设备控制通道隔离） */
    private final SignalingSessionManager signalingSessionManager;
    private final RemoteServiceClient remoteServiceClient;

    public WebRTCSignalWebSocketHandler(SignalingSessionManager signalingSessionManager,
                                        RemoteServiceClient remoteServiceClient) {
        this.signalingSessionManager = signalingSessionManager;
        this.remoteServiceClient = remoteServiceClient;
    }

    // ==================== 生命周期 ====================

    @Override
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        String[] idPair = extractTenantAndDeviceId(session);
        if (idPair == null) {
            log.warn("[Signaling] 无法从 URI 中解析 tenantId/deviceId，关闭连接，session={}", session.getId());
            try { session.close(CloseStatus.BAD_DATA); } catch (Exception ignored) {}
            return;
        }
        String tenantId = idPair[0];
        String deviceId = idPair[1];

        sessionContextMap.put(session.getId(), new SessionContext(tenantId, deviceId));

        // 仅按 deviceId 注册：设备上行信令通过 Redis Stream 回传时，按 deviceId 查找前端会话
        signalingSessionManager.addSession(deviceId, session);

        log.info("[Signaling] 前端信令连接建立, tenantId={}, deviceId={}, sessionId={}",
                tenantId, deviceId, session.getId());
    }

    @Override
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) {
        SessionContext ctx = sessionContextMap.get(session.getId());
        if (ctx == null) {
            log.warn("[Signaling] 未知 session 发送消息，丢弃，session={}", session.getId());
            return;
        }

        String payload = message.getPayload();
        WebRTCFromOutsideMessage frontendMsg;
        try {
            frontendMsg = JSONUtil.toBean(payload, WebRTCFromOutsideMessage.class);
        } catch (Exception e) {
            log.error("[Signaling] 消息解析失败, tenantId={}, deviceId={}, session={}, error={}",
                    ctx.tenantId, ctx.deviceId, session.getId(), e.getMessage(), e);
            return;
        }

        log.info("[Signaling] 收到前端信令, tenantId={}, deviceId={}, type={}, channelId={}",
                ctx.tenantId, ctx.deviceId, frontendMsg.getType(), frontendMsg.getChannelId());

        String type = frontendMsg.getType();
        if (type == null || type.isBlank()) {
            log.warn("[Signaling] 缺少 type 字段，丢弃消息");
            return;
        }

        String channelId = (frontendMsg.getChannelId() != null && !frontendMsg.getChannelId().isBlank())
                ? frontendMsg.getChannelId() : DEFAULT_CHANNEL_ID;

        // 前端所有信令消息 → Redis Stream → message-engine → MQTT 下发给设备
        WebRTCToMessage toMessage = WebRTCToMessage.builder()
                .type(type)
                .from(ctx.tenantId)
                .channelId(channelId)
                .payload(frontendMsg.getPayload())
                .build();

        String json = JSONUtil.toJsonStr(toMessage);
        String targetDeviceId = ctx.deviceId;
        remoteServiceClient.sentSignalMessage(targetDeviceId, json);

        log.info("[Signaling] 已转发前端信令到 Redis Stream, type={}, targetDeviceId={}, channelId={}",
                type, targetDeviceId, channelId);
    }

    @Override
    public void handleTransportError(@NonNull WebSocketSession session, @NonNull Throwable exception) throws Exception {
        SessionContext ctx = sessionContextMap.get(session.getId());
        String deviceId = ctx != null ? ctx.deviceId : "unknown";
        log.error("[Signaling] 传输错误, deviceId={}, session={}, error={}", deviceId, session.getId(), exception.getMessage());
        session.close(CloseStatus.SERVER_ERROR);
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session, @NonNull CloseStatus status) {
        SessionContext ctx = sessionContextMap.remove(session.getId());
        if (ctx == null) return;

        // 仅移除 deviceId 注册
        signalingSessionManager.removeSession(ctx.deviceId, session);

        log.info("[Signaling] 前端信令连接关闭, tenantId={}, deviceId={}, session={}, status={}",
                ctx.tenantId, ctx.deviceId, session.getId(), status);
    }

    // ==================== 工具方法 ====================

    /**
     * 从 WebSocket URI 中提取 tenantId 和 deviceId。
     * URI 格式：/ce/signaling/{tenantId}/{deviceId}
     *
     * @return [tenantId, deviceId]，解析失败返回 null
     */
    private String[] extractTenantAndDeviceId(WebSocketSession session) {
        URI uri = session.getUri();
        if (uri == null) return null;

        String path = uri.getPath();
        if (path == null || !path.startsWith(WEBRTC_PREFIX)) return null;

        String remaining = path.substring(WEBRTC_PREFIX.length());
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
