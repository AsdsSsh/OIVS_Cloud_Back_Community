package com.ovis.cloud.equipment.websockettask;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 按 deviceId 隔离的 WebSocket 会话管理器。
 * <p>
 * 数据结构：deviceId → Set&lt;WebSocketSession&gt;
 * </p>
 */
@Slf4j
@Component
public class WebSocketSessionManager {

    /** deviceId → 该设备的所有 WebSocket 会话 */
    private final Map<String, Set<WebSocketSession>> deviceSessions = new ConcurrentHashMap<>();

    // ==================== 会话管理 ====================

    /**
     * 添加会话
     *
     * @return true 表示该设备之前没有任何会话（第一个连接）
     */
    public synchronized boolean addSession(String deviceId, WebSocketSession session) {
        Set<WebSocketSession> sessions = deviceSessions
                .computeIfAbsent(deviceId, k -> new CopyOnWriteArraySet<>());
        sessions.add(session);
        return sessions.size() == 1;
    }

    /**
     * 移除会话
     *
     * @return true 表示该设备已无任何在线会话
     */
    public synchronized boolean removeSession(String deviceId, WebSocketSession session) {
        Set<WebSocketSession> sessions = deviceSessions.get(deviceId);
        if (sessions == null) return true;

        sessions.remove(session);
        if (sessions.isEmpty()) {
            deviceSessions.remove(deviceId);
            return true;
        }
        return false;
    }


    /**
     * 向指定设备的所有会话发送文本消息
     */
    public void sendText(String deviceId, String message) {
        Set<WebSocketSession> sessions = deviceSessions.get(deviceId);
        if (sessions == null) return;

        TextMessage textMessage = new TextMessage(message);
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(textMessage);
                } catch (IOException e) {
                    log.warn("文本发送失败，deviceId={}，session={}", deviceId, session.getId(), e);
                }
            }
        }
    }

    /**
     * 向所有设备的所有会话广播文本消息
     */
    public void broadcast(String message) {
        for (String deviceId : deviceSessions.keySet()) {
            sendText(deviceId, message);
        }
    }


    /**
     * 向指定设备的所有会话发送二进制消息
     */
    public void sendBinary(String deviceId, byte[] data) {
        Set<WebSocketSession> sessions = deviceSessions.get(deviceId);
        if (sessions == null) return;

        BinaryMessage binaryMessage = new BinaryMessage(data);
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(binaryMessage);
                } catch (IOException e) {
                    log.warn("二进制发送失败，deviceId={}，session={}", deviceId, session.getId(), e);
                }
            }
        }
    }

    /**
     * 向所有设备的所有会话广播二进制消息
     */
    public void broadcastBinary(byte[] data) {
        for (String deviceId : deviceSessions.keySet()) {
            sendBinary(deviceId, data);
        }
    }


    /**
     * 指定设备是否有在线会话
     */
    public boolean hasOnlineSession(String deviceId) {
        Set<WebSocketSession> sessions = deviceSessions.get(deviceId);
        return sessions != null && !sessions.isEmpty();
    }

    /**
     * 当前在线设备数
     */
    public int onlineDeviceCount() {
        return deviceSessions.size();
    }
}