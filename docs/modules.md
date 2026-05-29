# OVISCloud — 多租户 IoT 设备管理云平台

## 项目概述

OVISCloud 是一个基于微服务架构的**多租户物联网设备管理云平台**，提供设备注册、实时运控、状态监控、手持终端管理、WebRTC 视频信令中继等功能。平台采用 **Java 21 + Spring Boot 3.2 + Spring Cloud 2023** 技术栈，通过 Redis Streams 实现服务间异步消息通信，gRPC 实现同步远程调用，MQTT 实现设备协议接入，WebSocket（二进制 + 文本）实现实时双向通信。

## 技术栈

| 分类 | 技术 |
|------|------|
| 语言 & 框架 | Java 21、Spring Boot 3.2、Spring Cloud 2023 |
| API 网关 | Spring Cloud Gateway（全局鉴权、限流、负载均衡） |
| 数据库 | PostgreSQL（按租户 Schema 隔离） |
| 缓存 & 消息 | Redis（缓存、会话、分布式锁）、Redis Streams（服务间异步消息总线，13 条 Stream） |
| 设备通信 | MQTT（Eclipse Paho）、WebSocket（6 字节二进制帧运控协议）、WebRTC 信令 |
| 服务间调用 | gRPC + Protobuf |
| ORM | MyBatis（注解方式） |
| 认证 | JWT（网关层统一校验，HS256，Redis 在线状态追踪） |
| 构建 | Maven 多模块 / Go modules（network-gateway-go） |
| 并行实现 | Go 1.22（chi · gorilla/websocket · go-redis · golang-jwt） |

## 系统架构

```
┌─────────┐      ┌──────────────────┐      ┌───────────────┐      ┌─────────────────┐
│  前端/   │ HTTP │  network-gateway │ 路由  │  user-auth    │      │  core-equipment │
│  客户端  │─────→│  (8080)          │─────→│  (8082)       │      │  (8081)         │
└─────────┘      └──────────────────┘      └───────────────┘      └─────────────────┘
                         │                        │ gRPC                  │
                         │                        ▼                      │ Redis Streams
┌──────────────┐         │                                      ┌─────────▼────────┐
│ handheld-    │ WS/HTTP │                                      │ message-engine   │
│ terminal     │◄────────┘                                      │ (8083)           │
│ (8085)       │                                                └────────┬─────────┘
└──────────────┘                                                         │ MQTT
                                                                  ┌─────▼─────┐
                                                                  │   设备     │
                                                                  └───────────┘
```

## 核心特性

- **多租户数据隔离**：用户注册时自动创建独立 PostgreSQL Schema（`tenant_{id}`），包含设备模板、设备实例、指令日志、数据记录等表，实现租户间数据完全隔离
- **设备控制互斥锁**：基于 Redis 的 `DeviceControlLockService`，同一设备同一时间仅允许一个操作端控制
- **二进制 WebSocket 运控协议**：自定义 6 字节二进制帧格式，低延迟实时控制设备运动
- **Redis Streams 消息总线**：13 条 Stream 覆盖运动指令、设备订阅、心跳、状态上报、WebRTC 信令等场景，支持消费者组
- **手持终端全生命周期管理**：注册→配对码绑定→审批→在线管控→设备状态缓存

---

# 模块功能详解

## common（公共库）

共享代码模块，不可独立运行，被其他所有服务模块依赖。

```xml
<dependency>
    <groupId>com.ovis.cloud</groupId>
    <artifactId>common</artifactId>
    <version>1.0</version>
</dependency>
```

**包含内容：**
- `JwtHelper`：JWT 令牌生成与校验工具
- `RedisStreamPublisher` / `RedisStreamConstants`：Redis Streams 消息发布工具，定义 13 条 Stream Key（运动指令、设备订阅、心跳、状态、WebRTC 信令等）
- `DeviceControlLockService`：基于 Redis 的设备控制分布式互斥锁
- `MQTTTopicBuilder`：MQTT 主题构建工具
- `MoveCommandMapper`：运动指令映射
- Protobuf 定义：`user_service.proto`、`terminal_service.proto`（gRPC 服务接口定义）
- 公共配置：线程池、Swagger、定时任务等
- 公共数据模型

## network-gateway（API 网关）

Spring Cloud Gateway 网关服务，所有外部请求的统一入口。

- **端口**：8080
- **全局鉴权过滤器**（`AuthGlobalFilter`）：拦截所有非白名单请求，校验 JWT 合法性，向下游注入 `X-User-Id` / `X-User-Token` 请求头
- **用户在线状态追踪**：通过 Redis 记录用户在线状态，支持重复登录检测
- **CORS 跨域配置**
- **路由转发 & 负载均衡**

## network-gateway-go（API 网关 · Go 并行实现）

与上述 Java 网关一一对应的 Go 重写版本，用于灰度替换与多语言验证。详见 [`network-gateway-go/README.md`](../network-gateway-go/README.md)。

- **端口**：8090（与 Java 网关 `8080` 并存）
- **技术栈**：`chi` 路由 + `net/http/httputil` 反向代理 + `gorilla/websocket` + `go-redis/v9` + `golang-jwt/v5`
- **构建状态**：`go build ./...` 通过，Linux amd64 二进制可交叉编译
- **中间件链**（请求顺序）：
  1. `logging`：结构化访问日志（method/path/status/latency_ms/bytes/user_id）
  2. `cors`：CORS，等价于 Java `CorsGlobalConfig`（echoes origin，allowCredentials=true）
  3. `auth`：JWT 校验 + Ant 白名单 + Redis DB 12 登录态同步
- **契约对齐**：共享同一 JWT secret/issuer、同一 Redis DB 12 与登录态键 `gateway:login:token<userId>`、相同的白名单与 CORS 规则，向下游透传 `X-User-Id` / `X-User-Token` / `X-Request-Source`
- **目录边界**：`cmd/gateway` · `internal/config` · `internal/middleware/{auth,cors,logging}` · `internal/proxy/{http,ws}` · `internal/store/redis` · `internal/handler/health` · `internal/router`
- **灰度路径**：并行启动 → 流量镜像回放（GO-001~GO-009 用例）→ 按租户灰度切流 → 全量后下线 Java 网关

## user-auth（用户与租户服务）

用户认证、租户管理及计费服务。

- **端口**：8082
- **用户注册**：支持个人账户、企业主账户、企业子账户（工厂模式创建）
- **登录认证**：JWT 签发与校验
- **租户 Schema 隔离**：`TenantSchemaService` 在用户注册时自动创建 `tenant_{id}` PostgreSQL Schema，包含以下表：
  - `equipment_template`（装备模板）
  - `equipment_instance`（装备实例）
  - `command_log`（指令日志）
  - `data_record`（数据记录）
  - `sub_account`（子账户）
- **gRPC 服务端**：`UserGrpcService` 暴露 `GetUserById`、`GetUserIdById` 接口，供其他服务同步查询用户信息
- **付费计价引擎**

## core-equipment（核心设备服务）

核心设备管理服务，负责设备模板/实例的 CRUD 及实时运控。

- **端口**：8081
- **设备管理**（REST API）：
  - **装备模板**：定义设备通用属性和规格（类型、制造商、型号、协议、属性 Schema 等）
  - **装备实例**：从模板创建具体设备，包含序列号、运行状态、属性数据
  - 模板 CRUD、实例 CRUD、状态更新等 REST 接口
- **二进制 WebSocket 运控**（`ControlWebSocketHandler`）：
  - 端点：`/ce/control/{tenantId}/{deviceId}`
  - 6 字节二进制帧协议，解码后通过 Redis Streams 发布至 message-engine
  - 集成 `DeviceControlLockService` 实现设备控制互斥
- **WebRTC 信令中继**（`WebRTCSignalWebSocketHandler`）：
  - 端点：`/ce/signaling/{tenantId}/{deviceId}`
  - 文本 WebSocket，转发 offer/answer/candidate 等 WebRTC 信令
- **动态租户数据源**：根据用户 ID 路由到对应租户 Schema
- **MyBatis 注解方式**数据库交互
- **远程调用**：预留 WebClient 能力，可从 message-engine / 第三方 IoT 平台获取数据

## message-engine（设备消息引擎）

设备消息汇聚、上下行转发与状态归并中心，合并原指令调度与数据处理职责。

- **端口**：8083
- **协议调度**：`ProtocolDispatcher` 根据设备协议类型路由至对应适配器：
  - `MqttProtocolAdapter`：通过 MQTT 协议下发指令
  - `WebSocketProtocolAdapter`：通过 WebSocket 直连下发指令
- **MQTT 客户端**：Eclipse Paho 客户端，`cleanSession=false`，文件持久化，自动重连，支持消息回退至 Redis Streams
- **Redis Streams 消费者**：
  - `MoveCommandStreamConsumer`：消费运动指令流
  - `CommandConsumerService`：消费通用指令流
- **MQTT 上行消息监听**：`MqttUpstreamListener` 接收设备上报数据
- **WebSocket 消息通道适配**：`DeviceWebSocketHandler` 保留备用消息通道能力
- **状态归并与数据处理**：消费上行 Stream，进行数据清洗、聚合、分析和后续持久化扩展

## handheld-terminal（手持终端服务）

手持终端（如手持遥控器）的全生命周期管理服务。

- **端口**：8085
- **终端注册**（`TerminalRegistrationService`）：
  - 已绑定终端信息存储于数据库
  - 待绑定/未绑定终端信息缓存于 Redis
  - 注册成功后签发 JWT，返回 MQTT / WebSocket 连接配置
- **终端绑定流程**：配对码生成 → 用户审批（approve/reject）→ 绑定完成
- **管理 WebSocket**（Management WebSocket）：
  - 终端通过管理 WebSocket 查询/管理其可控设备列表
  - `get_state` action：从 Redis 缓存查询设备在线状态，缓存未命中则标记为 offline
  - 分页查询终端可管理设备，从数据库获取设备列表后补充 Redis 缓存中的实时在线状态
- **二进制 WebSocket 运控**：
  - 端点：`/hd/control/{tenantId}/{terminalId}/{deviceId}`
  - 6 字节二进制帧协议，解码后发布至 Redis Streams
- **设备状态缓存**：`DeviceStatusRedisRepository` 维护设备在线状态的 Redis 缓存
- **Redis Stream 消费者**：监听设备上行数据流
- **终端可管理设备**（`TerminalManagedDeviceMapper`）：
  - 支持按终端 ID、状态、关键词分页查询
  - 设备在线状态批量更新与离线标记

## parent（依赖管理）

Maven 依赖版本统一管理模块，仅包含 `pom.xml`。

- 其他模块通过 `<relativePath>../parent/pom.xml</relativePath>` 继承公共依赖版本
- 统一管理 Spring Boot、Spring Cloud、gRPC、Protobuf 等依赖版本

---


# 未来可能需要添加的模块

## mqtt-persistence
- MQTT 消息持久化服务（目录已创建，**待实现**；Go 重写候选，优先级最高）
- 因为从零实现，可直接选用 Go：`paho.mqtt.golang` + `go-redis`，迁移成本为零

## 未来 Go 重构候选优先级

| 模块 | 推荐语言 | 理由 |
|------|---------|------|
| `mqtt-persistence` | Go ⭐⭐⭐ | 未实现，从零开始，I/O 密集 |
| `message-engine` | Go ⭐⭐⭐ | MQTT + Redis Streams 消息路由，goroutine 并发收益最大 |
| `handheld-terminal` | Go ⭐⭐ | 多 WebSocket Handler + 二进制协议 + gRPC Server |
| `core-equipment` | Java | 动态租户数据源路由，业务 CRUD 较重 |
| `basic-service` | Java | 用户注册/租户 Schema 建表，业务逻辑主体 |
| `path-planning` | Java | 算法库依赖待确认 |

## 开发者平台
- 提供开发者工具和接口文档等资源，帮助开发者更好地使用平台的功能
- 二次开发功能

