# network-gateway-go

并行落地的 Go 版网关，作为 `network-gateway`（Spring Cloud Gateway）的对照实现。
目标：在不影响现网 Java 网关的前提下，先实现“功能等价”，再灰度切流。

## 与 Java 网关的契约对齐

| 维度 | 来源 (Java) | Go 实现 |
| --- | --- | --- |
| JWT 校验 | `common/.../JwtHelper`（HS256, issuer=`user-auth`, Base64 优先） | `internal/middleware/auth` + `config.SecretBytes` |
| 白名单 | `application.yml#gateway.auth.white-list`（Ant 风格） | `config.yaml#gateway.auth.white_list` + `antMatch` |
| 登录态 | Redis DB 12，键 `gateway:login:token<userId>`，TTL 24h，重复登录踢旧 | `internal/store/redis` + auth 中间件 |
| 透传头 | `X-User-Id`、`X-User-Token`、`X-Request-Source` | auth 注入前两者；路由静态注入第三者 |
| CORS | `CorsGlobalConfig`：origin patterns `*`、credentials、`*` headers/methods、maxAge 3600 | `internal/middleware/cors` |
| 路由表 | `GatewayConfig`：HTTP + WS 8 条 | `config.yaml#routes` + `internal/router` |
| 健康检查 | `/network-gateway/health` 返回 `Result<String>` | `internal/handler/health` |

## 目录结构

```
network-gateway-go/
├── cmd/gateway/             # main 入口（优雅关闭 + JSON 结构化日志）
├── internal/
│   ├── config/              # YAML 配置模型 + JWT secret 归一化
│   ├── middleware/
│   │   ├── auth/            # JWT 校验 + Redis 登录态 + 白名单（Ant 风格）
│   │   ├── cors/            # CORS（与 Spring CorsGlobalConfig 等价语义）
│   │   └── logging/         # 请求访问日志（method/path/status/latency/bytes）
│   ├── proxy/http/          # 反向代理 (net/http/httputil)
│   ├── proxy/ws/            # WebSocket 反向代理 (gorilla/websocket)
│   ├── store/redis/         # Redis 客户端封装（DB 12，登录态 CRUD）
│   ├── handler/health/      # 健康检查 (/network-gateway/health)
│   └── router/              # chi 路由组装（中间件顺序：logging → cors → auth）
├── config.yaml              # 运行配置
├── go.mod                   # Go 1.22 模块定义
└── go.sum                   # 依赖锁
```

## 路由表

| 路径 | 上游 | 备注 |
| --- | --- | --- |
| `/auth/**` | `http://BasicService:8082` | |
| `/dispatch/**` | `http://MessageEngine:8083` | 注入 `X-Request-Source: gateway` |
| `/data/**` | `http://MessageEngine:8083` | 注入 `X-Request-Source: gateway` |
| `/equipment/**` | `http://CoreE:8081` | |
| `/terminal/**` | `http://Handheld:8086` | |
| `/hd/**` | `ws://Handheld:8086` | WebSocket |
| `/ce/**` | `ws://CoreE:8081` | WebSocket |
| `/path-planning/**` | `http://PathPlanning:8087` | |

## 构建与运行

### 本地开发（直接运行）

```powershell
cd network-gateway-go
go mod tidy
go run ./cmd/gateway -config config.yaml
```

> **注意**：本地运行时上游地址须改为端口映射地址（如 `http://127.0.0.1:8082`），因为 Docker 容器内服务名（`BasicService`）在宿主机上无法解析。

### 交叉编译（生成 Linux amd64 二进制）

```powershell
$env:CGO_ENABLED = "0"
$env:GOOS        = "linux"
$env:GOARCH      = "amd64"
go build -trimpath -ldflags="-s -w" -o network-gateway-go ./cmd/gateway
```

### Docker 部署（推荐）

与 Java 服务共享同一 Docker 网络，可直接解析服务 DNS 名称（`BasicService`、`CoreE` 等）。

**1. 先完成交叉编译，再构建镜像：**

```dockerfile
# Dockerfile（放在 network-gateway-go/ 目录下）
FROM alpine:3.19
RUN apk add --no-cache tzdata ca-certificates \
    && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone
WORKDIR /app
COPY network-gateway-go .
COPY config.yaml .
EXPOSE 8090
ENTRYPOINT ["./network-gateway-go", "-config", "config.yaml"]
```

```powershell
# 在 network-gateway-go/ 目录执行
docker build -t ovis/network-gateway-go:latest .
```

**2. 加入已有 Java 服务网络运行：**

```bash
# 将 <your-docker-network> 替换为 Java 服务所在网络名（docker network ls 查看）
docker run -d \
  --name NetworkGatewayGo \
  --network <your-docker-network> \
  -p 8090:8090 \
  ovis/network-gateway-go:latest
```

**3. docker-compose 片段（追加到已有 compose 文件）：**

```yaml
services:
  network-gateway-go:
    image: ovis/network-gateway-go:latest
    container_name: NetworkGatewayGo
    ports:
      - "8090:8090"
    networks:
      - ovis-net          # 与其他 Java 服务同网络
    restart: unless-stopped

networks:
  ovis-net:
    external: true        # 引用已存在的网络，不重新创建
```

默认监听 `0.0.0.0:8090`（Java 网关仍使用 `8080`），便于双跑回放。

## 日志格式

访问日志由 `internal/middleware/logging` 以 JSON 结构输出，包含以下字段：

```json
{
  "time":       "2026-05-27T10:00:00+08:00",
  "level":      "INFO",           // INFO / WARN(≥400) / ERROR(≥500)
  "method":     "POST",
  "path":       "/auth/tenant/login",
  "remote":     "192.168.1.10:54321",
  "status":     200,
  "latency_ms": 12,
  "bytes":      128,
  "user_id":    "42",             // 鉴权通过后注入，白名单路径为空
  "query":      ""                // 有 Query String 时输出
}
```



1. **并行启动**：Java 网关 `:8080` 继续承担生产流量；Go 网关 `:8090` 接入内网压测 / 回放。
2. **流量回放**：将上游 LB / Nginx 的 1%~5% 流量镜像至 `:8090`，比对响应与 Redis 登录态行为。
3. **灰度切流**：在 LB 上按租户 / Header 分流逐步抬升到 100%。
4. **下线 Java 网关**：观察 24h 无回滚后关停 `network-gateway`，将 `:8090` 重命名为 `:8080`。

## 待办

- [ ] 补全 Dockerfile（已提供模板，需落地到文件）
- [ ] 对接 Docker Compose，与 Java 服务共享网络完成联调
- [ ] WebSocket 心跳与背压参数与现网 Java 实际取值对齐
- [ ] 与 `user-auth` 协作补齐 logout / 强制下线接口
- [ ] 集成 Prometheus metrics / OTLP traces（与 actuator 对照）
- [ ] GO-001~GO-009 回归测试完成后更新 `docs/test-report.md`
