package com.ovis.cloud.messageengine.protocol;

import cn.hutool.json.JSONUtil;
import com.ovis.cloud.messageengine.model.CommandResult;
import com.ovis.cloud.messageengine.model.DeviceCommand;
import model.constants.ProtocolType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket 协议适配器
 * 通过 WebSocket 连接向设备下发指令
 * 设备主动连接到本服务的 WebSocket 端点后，以 deviceId 注册会话
 */
@Slf4j
@Component
public class WebSocketProtocolAdapter implements ProtocolAdapter {

    /**
     * 已连接的设备 WebSocket 会话，key = deviceId
     */
    private final Map<String, WebSocketSession> deviceSessions = new ConcurrentHashMap<>();

    @Override
    public ProtocolType supportedProtocol() {
        return ProtocolType.WEBSOCKET;
    }

    @Override
    public CommandResult sendCommand(DeviceCommand command) {
        String deviceId = command.getDeviceId();
        WebSocketSession session = deviceSessions.get(deviceId);

        if (session == null || !session.isOpen()) {
            log.warn("[WebSocket] 设备 {} 未连接或会话已关闭", deviceId);
            return CommandResult.builder()
                    .commandId(command.getCommandId())
                    .deviceId(deviceId)
                    .success(false)
                    .protocol(ProtocolType.WEBSOCKET)
                    .message("设备 WebSocket 未连接")
                    .timestamp(System.currentTimeMillis())
                    .tenantId(command.getTenantId())
                    .build();
        }

        String payloadJson = JSONUtil.toJsonStr(command.getPayload());
        log.info("[WebSocket] 向设备 {} 发送指令, payload={}", deviceId, payloadJson);

        try {
            session.sendMessage(new TextMessage(payloadJson));
            log.info("[WebSocket] 指令发送成功, commandId={}", command.getCommandId());
            return CommandResult.builder()
                    .commandId(command.getCommandId())
                    .deviceId(deviceId)
                    .success(true)
                    .protocol(ProtocolType.WEBSOCKET)
                    .message("WebSocket 指令发送成功")
                    .timestamp(System.currentTimeMillis())
                    .tenantId(command.getTenantId())
                    .build();
        } catch (IOException e) {
            log.error("[WebSocket] 指令发送失败, commandId={}, error={}", command.getCommandId(), e.getMessage(), e);
            return CommandResult.builder()
                    .commandId(command.getCommandId())
                    .deviceId(deviceId)
                    .success(false)
                    .protocol(ProtocolType.WEBSOCKET)
                    .message("WebSocket 指令发送失败: " + e.getMessage())
                    .timestamp(System.currentTimeMillis())
                    .tenantId(command.getTenantId())
                    .build();
        }
    }

    @Override
    public boolean isAvailable() {
        return true; // WebSocket 服务端始终可用，具体设备是否在线由会话判断
    }

    // ==================== 会话管理 ====================

    /**
     * 注册设备会话（设备连接时调用）
     */
    public void registerSession(String deviceId, WebSocketSession session) {
        deviceSessions.put(deviceId, session);
        log.info("[WebSocket] 设备 {} 已注册会话, 当前连接数={}", deviceId, deviceSessions.size());
    }

    /**
     * 移除设备会话（设备断开时调用）
     */
    public void removeSession(String deviceId) {
        deviceSessions.remove(deviceId);
        log.info("[WebSocket] 设备 {} 已移除会话, 当前连接数={}", deviceId, deviceSessions.size());
    }

    /**
     * 检查设备是否在线
     */
    public boolean isDeviceOnline(String deviceId) {
        WebSocketSession session = deviceSessions.get(deviceId);
        return session != null && session.isOpen();
    }

    /**
     * 获取当前在线设备数
     */
    public int getOnlineDeviceCount() {
        return deviceSessions.size();
    }
}

