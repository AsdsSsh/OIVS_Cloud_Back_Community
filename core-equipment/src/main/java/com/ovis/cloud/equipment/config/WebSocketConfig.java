package com.ovis.cloud.equipment.config;

import com.ovis.cloud.equipment.web.websocket.ControlWebSocketHandler;
import com.ovis.cloud.equipment.web.websocket.WebRTCSignalWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final ControlWebSocketHandler controlWebSocketHandler;
    private final WebRTCSignalWebSocketHandler webRTCSignalWebSocketHandler;
    private final WebSocketAuthInterceptor webSocketAuthInterceptor;

    public WebSocketConfig(ControlWebSocketHandler controlWebSocketHandler,
                           WebSocketAuthInterceptor webSocketAuthInterceptor,
                           WebRTCSignalWebSocketHandler webRTCSignalWebSocketHandler) {
        this.controlWebSocketHandler = controlWebSocketHandler;
        this.webSocketAuthInterceptor = webSocketAuthInterceptor;
        this.webRTCSignalWebSocketHandler = webRTCSignalWebSocketHandler;
    }

    // ws://127.0.0.1:8081/ce/control/{tenantId}/{deviceId}?token=xxx
    // ws://127.0.0.1:8081/ce/signaling/{tenantID}/{deviceId} 暂时没有token TODO 后续考虑加上身份认证
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(controlWebSocketHandler, "/ce/control/**")
                .addHandler(webRTCSignalWebSocketHandler, "/ce/signaling/**")
                .addInterceptors(webSocketAuthInterceptor)
                .setAllowedOrigins("*");
    }
}
