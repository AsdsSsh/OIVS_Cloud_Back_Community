package com.ovis.cloud.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovis.cloud.gateway.config.AuthProperties;
import config.RedisDefaultConfig;
import config.JwtHelper;
import model.statics.Result;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * 网关全局权限校验过滤器
 * <p>
 * 1. 白名单路径直接放行
 * 2. 其余请求必须携带有效 JWT，否则返回 401
 * 3. 校验通过后将 userId 写入请求头 X-User-Id 传递给下游服务
 * 4. 校验通过后，检查是否重复登录，默认下线之前的登录（暂定）
 */
// TODO 用户在线功能需要完善 包括logout 之类的
@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(AuthGlobalFilter.class);


    private final RedisTemplate<String , String> redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AntPathMatcher pathMatcher = new AntPathMatcher();
    private final AuthProperties authProperties;
    private final JwtHelper jwtHelper;

    public AuthGlobalFilter(AuthProperties authProperties,
                            JwtHelper jwtHelper,
                            RedisTemplate<String , String> redisTemplate) {
        this.authProperties = authProperties;
        this.jwtHelper = jwtHelper;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // 白名单放行
        if (isWhiteListed(path)) {
            return chain.filter(exchange);
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || authHeader.isBlank()) {
            log.warn("请求 [{}] 缺少 Authorization 头", path);
            return unauthorizedResponse(exchange, "未提供认证令牌");
        }

        String token = authHeader.startsWith("Bearer ") ? authHeader.substring(7) : authHeader;

        Claims claims;
        try {
            claims = jwtHelper.parseClaims(token);
        } catch (ExpiredJwtException e) {
            log.warn("请求 [{}] 令牌已过期", path);
            return unauthorizedResponse(exchange, "认证令牌已过期");
        } catch (Exception e) {
            log.warn("请求 [{}] 令牌无效: {}", path, e.getMessage());
            return unauthorizedResponse(exchange, "认证令牌无效");
        }

        // 从 claims 中提取用户信息，透传给下游微服务
        String userId = claims.getSubject();
        ServerHttpRequest mutatedRequest = request.mutate()
                .header("X-User-Id", userId)
                .header("X-User-Token", token)
                .build();

        // 先检查用户是否已在线
        Optional.ofNullable(redisTemplate.opsForValue().get(RedisDefaultConfig.REDIS_KEY_PREFIX_FOR_LOGIN + userId))
                .ifPresent(existingToken -> {
                    // 之前的用户登录的时候会发现不相同，从而踢掉现在的登录
                    if (!existingToken.equals(token)) {
                        log.info("用户 [{}] 发现重复登录，已下线之前的登录", userId);
                        redisTemplate.delete(RedisDefaultConfig.REDIS_KEY_PREFIX_FOR_LOGIN + userId);
                    }
                });

        // 存入 Redis，记录用户在线状态
        redisTemplate.opsForValue()
                .set(RedisDefaultConfig.REDIS_KEY_PREFIX_FOR_LOGIN + userId, token ,
                        RedisDefaultConfig.REDIS_EXPIRE_SECONDS_FOR_LOGIN, TimeUnit.SECONDS);
        return chain.filter(exchange.mutate()
                .request(mutatedRequest)
                .build()
        );
    }

    /**
     * 判断请求路径是否命中白名单
     */
    private boolean isWhiteListed(String path) {
        return authProperties.getWhiteList().stream()
                .anyMatch(pattern -> pathMatcher.match(pattern, path)
                );
    }

    /**
     * 返回 401 未授权 JSON 响应
     */
    private Mono<Void> unauthorizedResponse(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        Result<String> result = new Result<String>().unAuth(message);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(result);
        } catch (JsonProcessingException e) {
            bytes = ("{\"state\":401,\"description\":\"Authorization invalid.\",\"receive\":\""
                    + message + "\"}").getBytes(StandardCharsets.UTF_8);
        }

        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }


    @Override
    public int getOrder() {
        // 优先级最高，确保在其他过滤器之前执行鉴权
        return -100;
    }
}

