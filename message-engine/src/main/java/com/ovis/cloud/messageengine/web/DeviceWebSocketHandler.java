package com.ovis.cloud.messageengine.web;

import com.ovis.cloud.messageengine.protocol.WebSocketProtocolAdapter;
import lombok.extern.slf4j.Slf4j;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * 设备 WebSocket 连接处理器
 * 设备通过 ws://host:port/ws/device/{deviceId} 连接
 * URL 中最后一段为 deviceId
 */
@Slf4j
@Component
public class DeviceWebSocketHandler extends TextWebSocketHandler {

    private final WebSocketProtocolAdapter webSocketAdapter;

    public DeviceWebSocketHandler(WebSocketProtocolAdapter webSocketAdapter) {
        this.webSocketAdapter = webSocketAdapter;
    }

    @Override
    public void afterConnectionEstablished(@NonNull WebSocketSession session) {
        String deviceId = extractDeviceId(session);
        if (deviceId != null) {
            webSocketAdapter.registerSession(deviceId, session);
            log.info("[WebSocket] 设备 {} 已连接, sessionId={}", deviceId, session.getId());
        } else {
            log.warn("[WebSocket] 无法从 URI 中解析 deviceId, sessionId={}", session.getId());
        }
    }

    @Override
    protected void handleTextMessage(@NonNull WebSocketSession session, TextMessage message) {
        String deviceId = extractDeviceId(session);
        log.info("[WebSocket] 收到设备 {} 的消息: {}", deviceId, message.getPayload());
        // TODO: 可以在此处理设备上报的数据，转发到 message-engine
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session, @NonNull CloseStatus status) {
        String deviceId = extractDeviceId(session);
        if (deviceId != null) {
            webSocketAdapter.removeSession(deviceId);
            log.info("[WebSocket] 设备 {} 已断开, sessionId={}, status={}", deviceId, session.getId(), status);
        }
    }

    @Override
    public void handleTransportError(@NonNull WebSocketSession session, @NonNull Throwable exception) {
        String deviceId = extractDeviceId(session);
        log.error("[WebSocket] 设备 {} 传输错误: {}", deviceId, exception.getMessage(), exception);
        if (deviceId != null) {
            webSocketAdapter.removeSession(deviceId);
        }
    }

    /**
     * 从 WebSocket URI 中提取 deviceId
     * URI 格式: /ws/device/{deviceId}
     */
    private String extractDeviceId(WebSocketSession session) {
        if (session.getUri() == null) return null;
        String path = session.getUri().getPath();
        // 取路径最后一段作为 deviceId
        String[] segments = path.split("/");
        if (segments.length > 0) {
            return segments[segments.length - 1];
        }
        return null;
    }
}

