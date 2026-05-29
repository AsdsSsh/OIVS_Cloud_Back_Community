# OVISCloud — 社区版（Community Edition）

多租户 IoT 设备管理云平台，基于微服务架构，提供设备注册、实时运控、状态监控、WebRTC 视频信令中继等功能。

## 项目简介

OVISCloud 是一个面向物联网场景的多租户设备管理云平台，旨在为企业和开发者提供开箱即用的设备接入、实时控制与数据管理能力。

平台采用 Java 21 + Spring Boot 3.2 + Spring Cloud 2023 技术栈，以 Spring Cloud Gateway 作为统一入口实现全局 JWT 鉴权与路由转发。数据层通过 PostgreSQL 按租户 Schema 隔离，用户注册时自动创建独立 Schema，实现租户间数据完全隔离。设备通信支持 MQTT 与 WebSocket 双协议接入，调度引擎根据设备协议类型自动路由下发指令；其中 WebSocket 运控采用自定义 6/14 字节二进制帧协议，可实现毫秒级低延迟实时控制。服务间通过 Redis Streams（15 条 Stream）进行异步消息通信，覆盖运动指令、心跳、状态上报、设备订阅、WebRTC 信令等场景；高频同步查询（如用户信息）则通过 gRPC + Protobuf 完成。平台还内置了 WebRTC 信令中继能力，支持浏览器与设备间点对点视频通话，以及基于 Redis 的设备控制分布式互斥锁，确保同一设备同一时刻仅允许一个操作端控制。

另外提供一个 Go 语言实现的轻量网关（`network-gateway-go`），与 Java 网关功能对齐，支持灰度并行部署。

## 核心特性

- **多租户数据隔离** — 用户注册时自动创建独立 PostgreSQL Schema（`tenant_{id}`），包含设备模板、设备实例、指令日志、数据记录、子账户等表，租户间数据完全隔离，互不可见。
- **双协议设备接入** — 同时支持 MQTT 和 WebSocket 两种设备通信协议，调度引擎内置协议路由器（策略模式），根据设备在线协议类型自动选择下发通道。
- **低延迟二进制运控** — 提供 V1（6 字节固定帧）和 V2（14 字节固定帧）两套二进制协议，省去 JSON 序列化开销。V2 支持多轴同步控制（三轴速度 + 姿态角），适用于对实时性要求极高的遥控操作场景。
- **Redis Streams 异步消息总线** — 服务间通信统一使用 Redis Streams，共定义 15 条 Stream，覆盖运动指令下发、设备订阅/注册、心跳上报、状态变更、位姿上报、通用数据上行、媒体控制、WebRTC 信令、路径规划等全部业务场景，支持消费者组和消息积压保护（每条 Stream 上限 10000 条）。
- **gRPC 同步调用** — 高频跨服务查询（如根据用户 ID 获取用户信息、终端注册）通过 gRPC + Protobuf 完成，接口定义集中在 `common/src/main/proto/` 目录下。
- **设备控制分布式互斥锁** — `DeviceControlLockService` 基于 Redis + Lua 脚本实现，SETNX 获取锁，TTL 30 秒 + 每 10 秒自动续期，compare-and-delete 释放锁，确保同一设备同一时刻仅允许一个操作端控制，支持断线重连自动续锁。
- **WebRTC 信令中继** — 内置 WebRTC 信令服务，前端通过 WebSocket 发起 offer/answer/candidate，经由 Redis Stream 和 MQTT 中继至设备端，支持浏览器与设备之间建立点对点视频/音频通话。
- **统一网关鉴权** — 所有外部请求经网关统一拦截，校验 JWT 合法性后向下游服务注入 `X-User-Id`、`X-User-Token` 等身份信息，业务服务无需重复实现认证逻辑。
- **可定制键位映射** — 支持全局预设 + 租户级 + 设备级三层键位映射，V1 协议使用 key→function 映射，V2 协议使用 function→key 映射（`functionMap`），可通过 REST API 动态配置与重置。
- **多账户体系** — 支持个人账户、企业主账户、企业子账户三种类型，通过工厂模式创建，企业主账户可管理下属子账户的权限与设备访问范围。
- **模块化微服务架构** — 项目拆分为 7 个 Maven 子模块（`network-gateway`、`core-equipment`、`basic-service`、`message-engine`、`path-planning`、`common`、`parent`），职责清晰，可独立部署和扩展。

## 系统架构

```
┌─────────┐      ┌──────────────────┐      ┌───────────────┐      ┌─────────────────┐
│  前端/   │ HTTP │  network-gateway │ 路由  │  basic-service│      │  core-equipment │
│  客户端  │─────→│  (Java:8080)     │─────→│  (8082)       │      │  (8081)         │
│          │      │  (Go:8090)       │      └──────┬────────┘      └────────┬────────┘
└─────────┘      └──────────────────┘             │ gRPC                    │
                         │                        ▼                         │ Redis Streams
                         │               ┌───────────────┐        ┌────────▼────────┐
                         │               │ path-planning │        │ message-engine  │
                         └──────────────→│  (8087)       │        │ (8083)          │
                                         └───────────────┘        └────────┬────────┘
                                                                           │ MQTT/WS
                                                                   ┌───────▼──────┐
                                                                   │     设备      │
                                                                   └──────────────┘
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
| `DB_HOST` | PostgreSQL 地址 | `localhost` |
| `DB_PORT` | PostgreSQL 端口 | `5432` |
| `DB_NAME` | 数据库名 | `ovis_cloud` |
| `DB_USERNAME` | 数据库用户名 | `ovis_cloud` |
| `DB_PASSWORD` | 数据库密码 | |
| `JWT_SECRET` | JWT 签名密钥（Base64，≥64 字符） | |
| `MQTT_HOST` | MQTT Broker 地址 | `localhost` |
| `MQTT_PORT` | MQTT 端口 | `1883` |
| `MQTT_USERNAME` | MQTT 用户名 | |
| `MQTT_PASSWORD` | MQTT 密码 | |
| `MONGODB_HOST` | MongoDB 地址（path-planning） | `localhost` |
| `MONGODB_USERNAME` | MongoDB 用户名 | |
| `MONGODB_PASSWORD` | MongoDB 密码 | |
| `COS_SECRET_ID` | 腾讯云 COS SecretId（文件上传） | |
| `COS_SECRET_KEY` | 腾讯云 COS SecretKey | |

## 技术栈

| 类别 | 技术 |
|------|------|
| 语言 / 框架 | Java 21, Spring Boot 3.2, Spring Cloud 2023 |
| API 网关 | Spring Cloud Gateway（Java）, Go + chi 路由（Go 灰度网关） |
| 数据库 | PostgreSQL（按租户 Schema 隔离）, MongoDB（路径规划） |
| 缓存 / 消息 | Redis — 缓存、会话、分布式锁、Streams 消息总线 |
| 服务间调用 | gRPC + Protobuf（同步）, Redis Streams（异步） |
| 设备协议 | MQTT（Eclipse Paho）, WebSocket（二进制帧 + 文本帧） |
| ORM / 迁移 | MyBatis, Flyway |
| 构建 | Maven 多模块, Go modules |

## 模块结构

### Java 服务

| 模块 | artifactId | 端口 | 说明 |
|------|-----------|------|------|
| `network-gateway` | `network-gateway` | 8080 | API 网关，全局 JWT 鉴权、路由转发、CORS |
| `core-equipment` | `core-equipment` | 8081 | 核心设备管理，设备模板/实例 CRUD，WebSocket 运控（二进制帧收发），WebRTC 信令中继 |
| `basic-service` | `basic-service` | 8082 | 用户认证（admin/tenant）、租户管理、Schema 自动创建、gRPC 用户查询服务、COS 文件上传 |
| `message-engine` | `message-engine` | 8083 | 指令调度与协议转换（MQTT ↔ WebSocket），Redis Streams 消费/生产，MQTT 上行监听 |
| `path-planning` | `path-planning` | 8087 | 路径规划服务，消费设备位姿上行数据，通过 Redis Stream 下发路径元数据 |
| `common` | `common` | — | 公共库：JWT 工具、Redis Stream 常量/发布器、gRPC Proto 定义、协议编解码策略、分布式锁、MQTT Topic 构建器 |
| `parent` | `parent` | — | Maven 父 POM，统一依赖版本管理 |

### Go 网关（灰度）

| 模块 | 端口 | 说明 |
|------|------|------|
| `network-gateway-go` | 8090 | Go 实现的高性能 API 网关，功能与 Java 网关对齐（JWT 鉴权、Redis 登录态校验、HTTP/WebSocket 反向代理），支持灰度并行部署 |

## Redis Streams 消息总线

服务间异步通信统一使用 Redis Streams，共 15 条 Stream，分为下行（Cloud → Device）和上行（Device → Cloud）两类：

### 下行 Stream（8 条）

| Stream Key | 说明 | 生产者 | 消费者 |
|------------|------|--------|--------|
| `stream:move-cmd` | 运动控制指令 | core-equipment | message-engine |
| `stream:tenant-subscribe-request` | 租户订阅请求 | core-equipment | message-engine |
| `stream:device-subscribe-request` | 设备订阅请求 | core-equipment | message-engine |
| `stream:device-command-request` | 设备通用指令 | core-equipment | message-engine |
| `stream:webrtc-signal` | WebRTC 信令下发 | core-equipment | message-engine |
| `stream:device-data-request` | 设备数据请求 | core-equipment | message-engine |
| `stream:device-history-request` | 历史数据请求 | core-equipment | message-engine |
| `stream:device-cloud-request` | 云端控制请求 | core-equipment | message-engine |

### 上行 Stream（7 条）

| Stream Key | 说明 | 生产者 | 消费者 |
|------------|------|--------|--------|
| `stream:device-subscribe-uplink` | 设备订阅上行 | message-engine | core-equipment |
| `stream:device-general-data-uplink` | 通用数据上行 | message-engine | core-equipment |
| `stream:device-heartbeat-uplink` | 设备心跳 | message-engine | core-equipment |
| `stream:device-state-uplink` | 设备状态变更 | message-engine | core-equipment |
| `stream:device-media-ctrl-uplink` | 媒体控制/WebRTC 应答上行 | message-engine | core-equipment |
| `stream:device-pose-uplink` | 设备位姿数据上行 | message-engine | path-planning |
| `stream:path-plan-metadata` | 路径规划元数据下行 | path-planning | message-engine |

- **消费者组**：`message-engine-group`、`core-equipment-group`、`path-planning-group`
- **积压保护**：每条 Stream 最大长度 `MAXLEN ~ 10000`

## MQTT Topic 规范

设备通过 MQTT 接入，Topic 模式为：

```
/oivs/{tenantId}/{deviceId}/{commandType}
```

| commandType | 方向 | 说明 |
|-------------|------|------|
| `subscribe` | Device → Cloud | 设备上线订阅（通配符：`/oivs/{tenantId}/+/up`） |
| `down` | Cloud → Device | 云端指令下发 |
| `up` | Device → Cloud | 通用数据上行 |
| `heartbeat` | Device → Cloud | 设备心跳 |
| `state` | Device → Cloud | 设备状态上报 |

## WebRTC 信令架构

```
浏览器/前端 ──WebSocket──→ core-equipment ──Redis Stream──→ message-engine ──MQTT──→ 设备
     ↑                          ↑                                                      │
     └──────────── WebSocket ────┘←── Redis Stream ←── MQTT ←─────────────────────────┘
```

- 前端通过 WebSocket 连接 `/ce/signaling/{tenantId}/{deviceId}?token=jwt` 发送 offer/answer/candidate
- 设备通过 MQTT topic `/oivs/{tenantId}/{deviceId}/down` 接收 `media_ctrl` 帧
- 设备应答通过 MQTT 上行，经 Redis Stream `stream:device-media-ctrl-uplink` 回到 core-equipment，再推送至前端
- 支持 `front_cam`（aiortc）和 `cyberdog_main`（bridge）两种通道模式

## 二进制运控协议

设备运控通道提供两套二进制帧协议，通过 WebSocket 连接 `/ce/control/{tenantId}/{deviceId}?token=jwt`：

| 版本 | 帧长度 | 帧结构 | 说明 |
|------|--------|--------|------|
| V1 | 6 字节 | `[version, keyId, eventType, analogValue(2B), speed]` | 单键控制，Big-Endian |
| V2 | 14 字节 | `[version, action, linearVelX/Y/Z(int16), angularVelZ(int16), targetPitch(int16), targetYaw(int16)]` | 多轴同步控制，支持 takeoff/land/stop/emergency |

协议支持通过策略模式（`ControlProtocolDispatcher` + 注册表）按版本号自动选择解码器。

## REST API 概览

### 认证服务（basic-service，8082）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/auth/admin/login` | 管理员登录 |
| POST | `/auth/admin/register` | 管理员注册 |
| POST | `/auth/tenant/login` | 租户登录 |
| POST | `/auth/tenant/register` | 租户注册 |
| GET | `/auth/user/admin/{id}` | 查询管理员 |
| GET | `/auth/user/tenant/{id}` | 查询租户 |
| POST | `/auth/purchase` | 订阅/购买 |

### 设备管理（core-equipment，8081）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/equipment/template/create` | 创建设备模板 |
| PUT | `/equipment/template/update/{id}` | 更新设备模板 |
| GET | `/equipment/template/list` | 模板列表 |
| DELETE | `/equipment/template/delete/{id}` | 删除模板 |
| POST | `/equipment/instance/create` | 创建设备实例 |
| PUT | `/equipment/instance/update/{id}` | 更新设备实例 |
| GET | `/equipment/instance/list/by-tenant` | 租户设备列表 |
| GET | `/equipment/instance/stats` | 设备统计 |
| DELETE | `/equipment/instance/delete/{id}` | 删除设备 |
| GET | `/equipment/key-mapping/effective` | 获取生效的键位映射 |
| PUT | `/equipment/key-mapping` | 更新键位映射 |
| POST | `/equipment/key-mapping/reset` | 重置键位映射 |
| GET | `/equipment/perf` | 性能指标（P50/P90/P99 延迟） |

### 路径规划（path-planning，8087）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/path-planning/plan` | 提交路径规划请求 |
| GET | `/path-planning/status/{id}` | 查询规划状态 |

## 数据库迁移

数据库版本通过 Flyway 管理，迁移脚本位于 `core-equipment/src/main/resources/db/migration/`：

| 版本 | 说明 |
|------|------|
| V1 | 创建 `control_key_preset`（全局预设）和 `control_key_mapping`（租户/设备级键位映射）表 |
| V2 | 插入默认键位预设（V1 协议 `keyMap`，schema v1.0），含方向键、动作键、自定义按钮 |
| V3 | `control_key_mapping` 新增 `device_id` 维度，支持设备级键位映射 |
| V4 | 迁移至 `functionMap` 结构（schema v2.0），function→key 映射替代 key→function，含 PL/pgSQL 转换函数 |

每个租户注册时自动创建独立 Schema（`tenant_{id}`），包含设备模板、设备实例、指令日志等表。

## 快速开始

### 环境要求

- JDK 21+
- Maven 3.9+
- PostgreSQL 15+
- Redis 7+
- MongoDB（path-planning 模块需要）
- MQTT Broker（如 EMQX）
- Go 1.22+（可选，仅 Go 网关需要）

### 构建

```bash
# Java 服务
mvn clean install -DskipTests

# Go 网关（可选）
cd network-gateway-go
go build -o gateway ./cmd/gateway/
```

### 启动顺序

1. PostgreSQL / Redis / MongoDB / MQTT Broker
2. `basic-service`（认证与租户管理）
3. `core-equipment`（设备管理）
4. `message-engine`（消息调度引擎）
5. `path-planning`（路径规划）
6. `network-gateway`（Java 网关，8080）或 `network-gateway-go`（Go 网关，8090）

## 项目结构

```
OVISCloud
├── parent/                     # Maven 父 POM，依赖版本管理
├── common/                     # 公共库
│   └── src/main/
│       ├── java/com/ovis/cloud/
│       │   └── config/         # Redis Stream 常量、发布器、分布式锁
│       └── proto/              # gRPC Protobuf 定义
├── basic-service/              # 用户认证服务 (8082)
├── core-equipment/             # 核心设备管理 (8081)
│   └── src/main/resources/db/
│       └── migration/          # Flyway 数据库迁移脚本
├── message-engine/             # 消息调度引擎 (8083)
├── path-planning/              # 路径规划服务 (8087)
├── network-gateway/            # Java API 网关 (8080)
├── network-gateway-go/         # Go 灰度网关 (8090)
│   ├── cmd/gateway/            # 程序入口
│   └── internal/
│       ├── middleware/auth/    # JWT 鉴权
│       ├── proxy/http/         # HTTP 反向代理
│       ├── proxy/ws/           # WebSocket 代理
│       └── store/redis/        # Redis 登录态管理
└── docs/                       # 详细设计文档与协议说明
```

## 文档

- [模块详细说明](./docs/modules.md)
- [微服务架构设计](./docs/microservice-design.md)
- [数据库设计](./docs/database-design.md)
- [WebRTC 信令协议](./docs/webrtc-signaling-protocol.md)
- [管理 WebSocket 协议](./docs/management-websocket-protocol.md)
- [手持终端运控协议](./docs/handheld-control-websocket-protocol.md)
- [键位映射 API](./docs/key-mapping-api.md)
- [二进制协议 V1](./docs/websocket-binary-protocol-v1.md)
- [二进制协议 V2](./docs/websocket-binary-protocol-v2.md)
- [Go 网关构建说明](./docs/go-build.md)
