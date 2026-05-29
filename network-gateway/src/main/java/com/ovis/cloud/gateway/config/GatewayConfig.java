package com.ovis.cloud.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayConfig {

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
            // oivs基础服务路由
            .route("basic_service_route", r -> r.path("/auth/**")
                    .uri("http://BasicService:8082"))
            // 设备消息引擎路由：下行指令与控制消息
            .route("message_engine_dispatch_route", r -> r.path("/dispatch/**")
                .filters(f -> f
                    .addRequestHeader("X-Request-Source", "gateway"))
                .uri("http://MessageEngine:8083"))
            // 设备消息引擎路由：上行数据与状态归并
            .route("message_engine_data_route", r -> r.path("/data/**")
                .filters(f -> f
                    .addRequestHeader("X-Request-Source", "gateway"))
                .uri("http://MessageEngine:8083"))
            // 设备服务路由
            .route("equipment_service", r -> r.path("/equipment/**")
                 .uri("http://CoreE:8081"))
            // 手持终端服务
            .route("handheld-terminal" , r -> r.path("/terminal/**")
                 .uri("http://Handheld:8086"))
            // 手持终端 websocket
            .route("handheld-terminal-websocket" , r -> r.path("/hd/**")
                 .uri("ws://Handheld:8086"))
            // 设备服务 websocket
            .route("core-equipment-websocket" , r -> r.path("/ce/**")
                 .uri("ws://CoreE:8081"))
            // 路径规划服务
            .route("path_planning_route" , r -> r.path("/path-planning/**")
                 .uri("http://PathPlanning:8087"))
            .build();
    }
}
