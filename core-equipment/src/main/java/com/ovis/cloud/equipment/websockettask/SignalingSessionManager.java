package com.ovis.cloud.equipment.websockettask;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * WebRTC 信令专用的 WebSocket 会话管理器。
 * <p>
 * 与 {@link WebSocketSessionManager}（设备控制端）完全隔离，
 * 避免信令消息误推到控制通道、控制帧误推到信令通道。
 * <p>
 * 数据结构：targetId → Set&lt;WebSocketSession&gt;
 * <br>targetId 可以是 tenantId 或 deviceId，取决于连接方的身份。
 */
@Slf4j
@Component
public class SignalingSessionManager {

    /** targetId → 该标识下的所有信令 WebSocket 会话 */
    private final Map<String, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();

    // ==================== 会话管理 ====================

    /**
     * 注册会话
     *
     * @param id      标识符（tenantId 或 deviceId）
     * @param session WebSocket 会话
     * @return true 表示该标识符之前没有任何会话（第一个连接）
     */
    public synchronized boolean addSession(String id, WebSocketSession session) {
        Set<WebSocketSession> set = sessions
                .computeIfAbsent(id, k -> new CopyOnWriteArraySet<>());
        set.add(session);
        return set.size() == 1;
    }

    /**
     * 移除会话
     *
     * @return true 表示该标识符已无任何在线会话
     */
    public synchronized boolean removeSession(String id, WebSocketSession session) {
        Set<WebSocketSession> set = sessions.get(id);
        if (set == null) return true;

        set.remove(session);
        if (set.isEmpty()) {
            sessions.remove(id);
            return true;
        }
        return false;
    }

    // ==================== 消息发送 ====================

    /**
     * 向指定标识符的所有信令会话发送 JSON 文本消息
     */
    public void sendText(String id, String json) {
        Set<WebSocketSession> set = sessions.get(id);
        if (set == null || set.isEmpty()) {
            log.debug("[Signaling] 目标 {} 无在线会话，消息丢弃", id);
            return;
        }

        TextMessage textMessage = new TextMessage(json);
        for (WebSocketSession session : set) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(textMessage);
                } catch (IOException e) {
                    log.warn("[Signaling] 发送失败，id={}，session={}", id, session.getId(), e);
                }
            }
        }
    }

    // ==================== 查询 ====================

    /**
     * 指定标识符是否有在线信令会话
     */
    public boolean hasOnlineSession(String id) {
        Set<WebSocketSession> set = sessions.get(id);
        return set != null && !set.isEmpty();
    }

    /**
     * 当前在线标识符数量
     */
    public int onlineCount() {
        return sessions.size();
    }
}

