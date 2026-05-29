package com.ovis.cloud.messageengine.event;

import org.springframework.context.ApplicationEvent;

/**
 * MQTT 重连完成事件
 * 当 Paho 自动重连成功后由 MqttConfig 发布，
 * MqttUpstreamListener 监听此事件以立即重新订阅
 */
public class MqttReconnectedEvent extends ApplicationEvent {

    private final boolean reconnect;

    public MqttReconnectedEvent(Object source, boolean reconnect) {
        super(source);
        this.reconnect = reconnect;
    }

    /** 是否为断线重连（true）还是首次连接（false） */
    public boolean isReconnect() {
        return reconnect;
    }
}

