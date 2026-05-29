package com.ovis.cloud.equipment.config;

import config.JwtHelper;
import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * WebSocket 握手鉴权拦截器。
 * 前端通过 query 参数传递 JWT：
 * ws://host:port/control/{tenantId}/{deviceId}?token=xxx
 * 校验通过后将 {@code userId} 写入 WebSocket session attributes，
 * Handler 可通过 {@code session.getAttributes().get("userId")} 获取。
 * TODO 后续希望加入对于租户是否可以操作设备的鉴权，避免恶意控制设备的情况发生
 */
@Slf4j
@Component
public class WebSocketAuthInterceptor implements HandshakeInterceptor {

    public static final String ATTR_USER_ID = "userId";
    public static final String ATTR_TOKEN = "token";

    private final JwtHelper jwtHelper;

    public WebSocketAuthInterceptor(JwtHelper jwtHelper) {
        this.jwtHelper = jwtHelper;
    }

    @Override
    public boolean beforeHandshake(@NonNull ServerHttpRequest request,
                                   @NonNull ServerHttpResponse response,
                                   @NonNull WebSocketHandler wsHandler,
                                   @NonNull Map<String, Object> attributes) {

        // 从 query 参数中获取 token
        String token = UriComponentsBuilder.fromUri(request.getURI())
                .build()
                .getQueryParams()
                .getFirst("token");

        if (token == null || token.isBlank()) {
            log.warn("[WS Auth] 握手失败：缺少 token 参数，uri={}", request.getURI());
            return false;
        }

        try {
            Claims claims = jwtHelper.parseClaims(token);

            if (jwtHelper.isExpired(claims)) {
                log.warn("[WS Auth] 握手失败：token 已过期，uri={}", request.getURI());
                return false;
            }

            String userId = claims.getSubject();
            attributes.put(ATTR_USER_ID, userId);
            attributes.put(ATTR_TOKEN, token);

            log.info("[WS Auth] 握手鉴权通过，userId={}，uri={}", userId, request.getURI());
            return true;

        } catch (Exception e) {
            log.warn("[WS Auth] 握手失败：token 无效，uri={}，原因={}", request.getURI(), e.getMessage());
            return false;
        }
    }

    @Override
    public void afterHandshake(@NonNull ServerHttpRequest request,
                               @NonNull ServerHttpResponse response,
                               @NonNull WebSocketHandler wsHandler,
                               Exception exception) {
        // no-op
    }
}

