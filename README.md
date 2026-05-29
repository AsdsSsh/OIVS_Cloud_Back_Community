# OVISCloud — 社区版（Community Edition）

多租户 IoT 设备管理云平台，基于微服务架构，提供设备注册、实时运控、状态监控、WebRTC 视频信令中继等功能。

## 项目简介

OVISCloud 是一个面向物联网场景的多租户设备管理云平台，旨在为企业和开发者提供开箱即用的设备接入、实时控制与数据管理能力。

平台采用 Java 21 + Spring Boot 3.2 + Spring Cloud 2023 技术栈，以 Spring Cloud Gateway 作为统一入口实现全局 JWT 鉴权与路由转发。数据层通过 PostgreSQL 按租户 Schema 隔离，用户注册时自动创建独立 Schema，实现租户间数据完全隔离。设备通信支持 MQTT 与 WebSocket 双协议接入，调度引擎根据设备协议类型自动路由下发指令；其中 WebSocket 运控采用自定义 6 字节二进制帧协议，可实现毫秒级低延迟实时控制。服务间通过 Redis Streams（13 条 Stream）进行异步消息通信，覆盖运动指令、心跳、状态上报、设备订阅、WebRTC 信令等场景；高频同步查询（如用户信息）则通过 gRPC + Protobuf 完成。平台还内置了 WebRTC 信令中继能力，支持浏览器与设备间点对点视频通话，以及基于 Redis 的设备控制分布式互斥锁，确保同一设备同一时刻仅允许一个操作端控制。

## 核心特性

- **多租户数据隔离** -- 用户注册时自动创建独立 PostgreSQL Schema（`tenant_{id}`），包含设备模板、设备实例、指令日志、数据记录、子账户等表，租户间数据完全隔离，互不可见。
- **双协议设备接入** -- 同时支持 MQTT 和 WebSocket 两种设备通信协议，调度引擎（dispatch-engine）内置协议路由器，根据设备协议类型自动选择下发通道。
- **低延迟二进制运控** -- WebSocket 运控通道采用自定义 6 字节二进制帧协议，省去 JSON 序列化开销，适用于对实时性要求极高的遥控操作场景。
- **Redis Streams 异步消息总线** -- 服务间通信统一使用 Redis Streams，共定义 13 条 Stream，覆盖运动指令下发、设备订阅/注册、心跳上报、状态变更、通用数据上行、媒体控制、WebRTC 信令等全部业务场景，支持消费者组和消息积压保护（每条 Stream 上限 10000 条）。
- **gRPC 同步调用** -- 高频跨服务查询（如根据用户 ID 获取用户信息）通过 gRPC + Protobuf 完成，避免 HTTP 调用的额外开销，Protobuf 接口定义集中在 common 模块的 `proto/` 目录下。
- **设备控制分布式互斥锁** -- 基于 Redis 实现的 `DeviceControlLockService`，确保同一台设备在同一时刻仅允许一个操作端进行控制，防止多端冲突。
- **WebRTC 信令中继** -- 内置 WebRTC 信令服务，支持浏览器与设备之间建立点对点视频/音频通话，信令通过 WebSocket 文本帧转发 offer/answer/candidate。
- **统一网关鉴权** -- 所有外部请求经 Spring Cloud Gateway 统一拦截，校验 JWT 合法性后向下游服务注入用户身份信息，业务服务无需重复实现认证逻辑。
- **多账户体系** -- 支持个人账户、企业主账户、企业子账户三种类型，通过工厂模式创建，企业主账户可管理下属子账户的权限与设备访问范围。
- **模块化微服务架构** -- 项目拆分为 7 个 Maven 子模块（`network-gateway`、`user-auth`、`core-equipment`、`dispatch-engine`、`data-processing`、`common`、`parent`），职责清晰，可独立部署和扩展。

## 系统架构

```
┌─────────┐      ┌──────────────────┐      ┌───────────────┐      ┌─────────────────┐
│  前端/   │ HTTP │  network-gateway │ 路由  │  user-auth    │      │  core-equipment │
│  客户端  │─────→│  (8080)          │─────→│  (8082)       │      │  (8081)         │
└─────────┘      └──────────────────┘      └───────────────┘      └─────────────────┘
                         │                        │ gRPC                  │
                         │                        ▼                      │ Redis Streams
                         │               ┌───────────────┐      ┌───────▼─────────┐
                         │               │  data-        │      │ dispatch-engine │
                         └──────────────→│  processing   │      │ (8083)          │
                                         │  (8084)       │      └────────┬────────┘
                                         └───────────────┘               │ MQTT
                                                                   ┌─────▼─────┐
                                                                   │   设备     │
                                                                   └───────────┘
```

## 社区版说明

本仓库为 OVISCloud 开源社区版，与企业版相比移除了以下内容：

| 移除内容 | 说明 |
|----------|------|
| 手持终端相关功能 | 手持终端全生命周期管理（注册、配对码绑定、审批、在线管控、设备状态缓存）及网关中 `/terminal/**`、`/hd/**` 路由仅在企业版中提供 |
| 生产环境配置 | 所有 `application.yml` 中的数据库地址、密码、Redis 密码、MQTT 凭证、JWT 密钥等敏感信息已替换为环境变量占位符 |

如需企业版功能，请联系我们获取商业授权。

## 配置说明

所有敏感配置已通过 Spring 环境变量占位符脱敏，启动前请设置以下环境变量：

| 环境变量 | 说明 | 示例 |
|----------|------|------|
| `REDIS_HOST` | Redis 地址 | `localhost` |
| `REDIS_PORT` | Redis 端口 | `6379` |
| `REDIS_PASSWORD` | Redis 密码 | |
| `DB_URL` | PostgreSQL JDBC URL | `jdbc:postgresql://localhost:5432/ovis_cloud` |
| `DB_USERNAME` | 数据库用户名 | `ovis_cloud` |
| `DB_PASSWORD` | 数据库密码 | |
| `JWT_SECRET` | JWT 签名密钥（Base64，≥64字符） | |
| `MQTT_BROKER_URL` | MQTT Broker 地址（dispatch-engine） | `tcp://localhost:1883` |
| `MQTT_CLIENT_ID` | MQTT 客户端 ID | `dispatch_engine` |
| `MQTT_USERNAME` | MQTT 用户名 | |
| `MQTT_PASSWORD` | MQTT 密码 | |

## 技术栈

- Java 21 / Spring Boot 3.2 / Spring Cloud 2023
- Spring Cloud Gateway — API 网关（鉴权、路由、限流）
- PostgreSQL — 按租户 Schema 隔离
- Redis — 缓存、会话、分布式锁、Streams 消息总线
- gRPC + Protobuf — 服务间同步调用
- MQTT（Eclipse Paho） — 设备协议接入
- WebSocket — 二进制运控 + WebRTC 信令
- MyBatis — ORM
- Maven — 多模块构建

## 模块结构

| 模块 | 端口 | 说明 |
|------|------|------|
| `network-gateway` | 8080 | API 网关，全局 JWT 鉴权、路由转发 |
| `core-equipment` | 8081 | 核心设备管理，模板/实例 CRUD，WebSocket 运控，WebRTC 信令 |
| `user-auth` | 8082 | 用户认证、租户管理、Schema 隔离、gRPC 服务、计费引擎 |
| `dispatch-engine` | 8083 | 指令调度与协议转换（MQTT / WebSocket），Redis Streams 消费 |
| `data-processing` | 8084 | 数据汇聚与处理（骨架） |
| `common` | — | 公共库（JWT、Redis 工具、Protobuf 定义、分布式锁等） |
| `parent` | — | Maven 依赖版本管理 |

## 快速开始

### 环境要求

- JDK 21+
- Maven 3.9+
- PostgreSQL 15+
- Redis 7+
- MQTT Broker（如 EMQX）

### 构建

```bash
mvn clean install
```

### 启动顺序

1. network-gateway
2. user-auth
3. core-equipment
4. dispatch-engine
5. data-processing

## 文档

- 详细模块说明请参阅 `docs/modules.md`
- [管理 WebSocket 协议](./docs/websocket-management-protocol.md)
- [WebRTC 信令协议](./docs/webrtc-signaling-protocol.md)
- [二进制协议 v1](./docs/binary-protocol-v1.md)
- [二进制协议 v2](./docs/binary-protocol-v2.md)
