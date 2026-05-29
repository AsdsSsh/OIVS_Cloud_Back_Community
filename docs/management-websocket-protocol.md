# 手持终端管理 WebSocket 接入文档

## 1. 概述

Management WebSocket 是 **前端管理面板** 与 **手持终端设备** 之间的双向通信桥梁。  
服务端不生成/模拟消息，只负责 **按角色路由转发**。

```
┌──────────┐                    ┌──────────┐                    ┌──────────┐
│  前端     │ ── 指令(0x01~03) →│  服务端   │── 转发指令 ──────→ │  终端     │
│  Admin   │                    │  Bridge  │                    │ Terminal │
│          │ ←── 状态/ACK ──── │          │ ←── 状态上报/ACK ──│          │
└──────────┘                    └──────────┘                    └──────────┘
```

---

## 2. 连接信息

### 前端管理面板（role=admin）

```
ws://host:8080/hd/management/{tenantId}/{terminalId}?token=<JWT>&role=admin
```

### 手持终端设备（role=terminal）

```
ws://host:8080/hd/management/{tenantId}/{terminalId}?token=<JWT>&role=terminal
```

| 参数 | 说明 | 示例 |
|------|------|------|
| `tenantId` | 终端归属的租户 ID | `tenant-001` |
| `terminalId` | 终端 ID（注册时返回） | `HANDHELD_ABC123` |
| `token` | JWT 令牌 | `eyJhbGci...` |
| `role` | 连接角色 | `admin`（默认） / `terminal` |

### 鉴权

握手阶段自动校验 JWT，失败直接拒绝连接（HTTP 403）。  
Token 来自终端注册接口 `POST /terminal/terminal/register` 返回的 `token` 字段。

---

## 3. 消息路由规则

| 发送方 | 消息类型 | 服务端行为 |
|--------|----------|------------|
| **terminal** → 二进制 `0x00` STATE | 状态上报 | → 转发给所有 **admin** |
| **terminal** → 二进制 ACK (eventType=1) | 指令确认 | → 转发给所有 **admin** |
| **terminal** → 文本 JSON | 任意上报 | → 转发给所有 **admin** |
| **admin** → 二进制 `0x01`/`0x02`/`0x03` | 管理指令 | → 转发给所有 **terminal** |
| **admin** → 二进制 `0x00` | 请求状态 | → 从 Redis 缓存查询在线状态 + DB 查终端信息，推送给 admin；**无在线标记则 status=offline** |
| **admin** → JSON `{"action":"reboot"}` | 文本指令 | → 转为二进制帧发给 **terminal** |
| **admin** → JSON `{"action":"get_state"}` | 查询状态 | → 从 Redis 缓存查询在线状态 + DB 查终端信息，推送给 admin；**无在线标记则 status=offline** |
| **admin** → JSON 其他 | 透传 | → 原样转发给 **terminal** |
| **服务端** → JSON `binding_request` | 绑定请求推送 | → 推送给 **terminal**（管理端发起绑定时触发） |
| **服务端** → JSON `binding_status` | 绑定状态变更 | → 推送给 **admin** + **terminal**（approve/reject/unbind 后触发） |

> **注意**：绑定事件使用 `msgType` 字段标识类型（区别于生命周期事件的 `type` 字段）。

### 终端不在线时的 Fallback

当没有 terminal 角色的 WebSocket 连接时：
- admin 发送指令 → 收到 JSON 错误提示 `{"type":"error","message":"终端不在线..."}`
- 服务端每 **30s** 从数据库查询终端状态推送给 admin（保证前端始终有数据）
- terminal 重新上线 → fallback 自动停止，admin 收到 `{"type":"terminal_online",...}`

---

## 4. 二进制帧协议

### 帧结构（固定 6 字节，大端字节序）

```
 Byte 0   │ Byte 1   │ Byte 2     │ Byte 3-4    │ Byte 5
 version  │ keyId    │ eventType  │ payload     │ reserved
 (uint8)  │ (uint8)  │ (uint8)    │ (uint16 BE) │ (uint8)
```

- **version** — 固定 `0x02`（管理协议）
- **keyId** — 管理命令类型
- **eventType** — `0` = 请求/上报，`1` = ACK 确认
- **payload** — 扩展数据（OTA 进度等，暂时为 `0`）
- **reserved** — 保留，固定 `0`

### keyId 定义

| keyId | 名称 | 方向 | 说明 |
|-------|------|------|------|
| `0x00` | `TERMINAL_STATE` | terminal → admin | 终端每 30s 上报一次状态 |
| `0x01` | `REBOOT` | admin → terminal → ACK → admin | 重启指令 |
| `0x02` | `OTA` | admin → terminal → ACK → admin | OTA 升级指令 |
| `0x03` | `CONFIG_UPDATE` | admin → terminal → ACK → admin | 配置更新指令 |

---

## 5. 生命周期事件（文本 JSON）

服务端会自动推送以下 JSON 事件给 admin：

### 终端上线

```json
← {"type": "terminal_online", "terminalId": "HANDHELD_ABC123", "timestamp": 1711036800000}
```

### 终端离线

```json
← {"type": "terminal_offline", "terminalId": "HANDHELD_ABC123", "timestamp": 1711036830000}
```

### DB Fallback 状态（终端不在线时）

```json
← {
    "type": "terminal_state",
    "source": "database",
    "terminalId": "HANDHELD_ABC123",
    "status": "online",
    "tenantId": "tenant-001",
    "hardwareVersion": "v2.1",
    "softwareVersion": "v1.3.0",
    "model": "HT-Pro",
    "timestamp": 1711036800000
  }
```

### 错误（终端不在线时下发指令）

```json
← {"type": "error", "message": "终端不在线，无法下发 REBOOT 指令", "terminalId": "HANDHELD_ABC123"}
```

### 绑定请求推送（`msgType` = `binding_request`）

管理端通过匹配码发起企业绑定后，服务端通过管理 WS 文本帧推送给 **terminal**：

```json
← {
    "msgType": "binding_request",
    "requestId": "req_abc123",
    "tenantId": "tenant-001",
    "tenantName": "示例企业",
    "requestedAt": 1773762251000,
    "expiresAt": 1773762551000
  }
```

| 字段 | 类型 | 说明 |
|------|------|------|
| `msgType` | string | 固定 `"binding_request"` |
| `requestId` | string | 绑定请求 ID（终端 approve/reject 时回传） |
| `tenantId` | string | 要绑定的租户 ID |
| `tenantName` | string | 租户名称（终端 UI 展示用） |
| `requestedAt` | long | 请求发起时间戳（毫秒） |
| `expiresAt` | long | 过期时间戳（毫秒） |

> 终端收到后应弹窗提示用户确认或拒绝。若事件丢失，终端通过 `GET /api/terminal/binding/pending` 轮询兜底。

### 绑定状态变更推送（`msgType` = `binding_status`）

绑定状态发生变化（approve / reject / unbind）后，服务端推送给 **admin + terminal**：

```json
← {
    "msgType": "binding_status",
    "status": "bound",
    "tenantId": "tenant-001",
    "bindingInfo": {
      "tenantId": "tenant-001",
      "tenantName": "示例企业",
      "boundAt": 1773762251000
    },
    "canSelfUnbind": true,
    "pendingRequest": null
  }
```

| 字段 | 类型 | 说明 |
|------|------|------|
| `msgType` | string | 固定 `"binding_status"` |
| `status` | string | `"bound"` / `"unbound"` / `"pending"` |
| `tenantId` | string | 当前绑定的租户 ID（unbound 时为空字符串） |
| `bindingInfo` | object \| null | 绑定详情（unbound 时为 null） |
| `canSelfUnbind` | boolean | 终端是否可自主解绑 |
| `pendingRequest` | object \| null | 待处理的绑定请求（无则 null） |

> 终端收到后应更新本地绑定状态并持久化。若事件丢失，终端通过 `GET /api/terminal/binding/status` 轮询兜底。

---

## 6. 交互示例

### 6.1 完整指令流程（终端在线）

```
Admin                         服务端 Bridge                    Terminal
  │                              │                               │
  │── 二进制 REBOOT 请求帧 ─────>│                               │
  │   [02 01 00 00 00 00]       │── 转发 ──────────────────────>│
  │                              │   [02 01 00 00 00 00]        │
  │                              │                               │── 执行重启
  │                              │<── REBOOT ACK ───────────────│
  │                              │   [02 01 01 00 00 00]        │
  │<── 转发 ACK ────────────────│                               │
  │   [02 01 01 00 00 00]       │                               │
```

### 6.2 终端状态上报

```
Admin                         服务端 Bridge                    Terminal
  │                              │                               │
  │                              │<── 二进制 STATE 帧 ──────────│
  │                              │   [02 00 00 00 00 00]        │
  │<── 转发 ────────────────────│                               │
  │   [02 00 00 00 00 00]       │                               │
```

### 6.3 get_state 查询（从缓存查询）

```
Admin                         服务端 Bridge
  │                              │
  │── JSON {"action":"get_state"}─>│
  │                              │   (查 Redis 在线状态 + DB 终端信息)
  │                              │
  │<── 二进制 STATE 帧 ──────────│   [02 00 00 statusCode 00 00]
  │<── JSON terminal_state ─────│   {"status":"online/offline/...","source":"database",...}
```

### 6.4 终端上下线

```
Admin                         服务端 Bridge                    Terminal
  │                              │                               │
  │   (admin 已连接)             │                               │
  │                              │<── terminal 建立连接 ────────│
  │<── terminal_online JSON ────│                               │
  │   (fallback 停止)           │                               │
  │                              │                               │
  │                              │<── terminal 断开连接 ────────│
  │<── terminal_offline JSON ───│                               │
  │   (fallback 启动)           │                               │
```

### 6.5 企业绑定事件推送

```
管理端(HTTP)                  服务端 Bridge                    Terminal(WS)
  │                              │                               │
  │── POST /binding/request ───>│                               │
  │   (匹配码发起绑定)          │                               │
  │                              │── binding_request JSON ─────>│
  │                              │   {"msgType":"binding_request"│
  │                              │    "requestId":"req_abc123"   │
  │                              │    "tenantId":"tenant-001"    │
  │                              │    "tenantName":"示例企业"    │
  │                              │    ...}                       │
  │                              │                               │
  │                              │                    用户点确认  │
  │                              │                               │
  │                              │  POST /binding/approve ◂─────│
  │                              │  (HTTP 接口)                  │
  │                              │                               │
  │                              │── binding_status JSON ──────>│
  │                              │   {"msgType":"binding_status" │
Admin(WS)                        │    "status":"bound"           │
  │<── binding_status JSON ─────│    "tenantId":"tenant-001"    │
  │   (同步推送给 admin)        │    ...}                       │
```

> 即使 WS 事件丢失，终端也会通过 `GET /binding/status` 和 `GET /binding/pending` 轮询兜底（绑定页每 5 秒一次）。

---

## 7. 前端接入参考（JavaScript）

```javascript
const tenantId = 'tenant-001';
const terminalId = 'HANDHELD_ABC123';
const token = 'eyJhbGci...';

// ========== 1. 连接（role=admin） ==========
let ws;
let reconnectDelay = 1000;
const MAX_DELAY = 30000;

function connect() {
  ws = new WebSocket(
    `ws://127.0.0.1:8086/management/${tenantId}/${terminalId}?token=${token}&role=admin`
  );
  ws.binaryType = 'arraybuffer';

  ws.onopen = () => {
    console.log('管理 WebSocket 已连接');
    reconnectDelay = 1000;
  };

  ws.onmessage = (event) => {
    if (event.data instanceof ArrayBuffer) {
      handleBinary(event.data);
    } else {
      handleText(event.data);
    }
  };

  // 断线指数退避重连：1s, 2s, 4s, 8s, 16s, 30s
  ws.onclose = () => {
    console.log(`断线，${reconnectDelay / 1000}s 后重连...`);
    setTimeout(() => {
      connect();
      reconnectDelay = Math.min(reconnectDelay * 2, MAX_DELAY);
    }, reconnectDelay);
  };
}

// ========== 2. 接收二进制帧 ==========
function handleBinary(buffer) {
  const view = new DataView(buffer);
  const keyId     = view.getUint8(1);
  const eventType = view.getUint8(2);
  const payload   = view.getUint16(3);

  const KEY_NAMES = { 0: 'STATE', 1: 'REBOOT', 2: 'OTA', 3: 'CONFIG_UPDATE' };

  if (keyId === 0x00) {
    console.log('终端状态帧, 正常:', payload === 0);
  } else if (eventType === 1) {
    console.log(`${KEY_NAMES[keyId]} 指令已被终端确认 (ACK)`);
  }
}

// ========== 3. 接收文本消息 ==========
function handleText(data) {
  const msg = JSON.parse(data);

  // ---- 绑定事件（msgType 字段） ----
  if (msg.msgType) {
    switch (msg.msgType) {
      case 'binding_request':
        console.log('📩 收到绑定请求:', msg.requestId, msg.tenantName);
        // 弹窗让管理员查看（终端侧由终端自行弹窗确认）
        break;
      case 'binding_status':
        console.log('🔗 绑定状态变更:', msg.status, msg.tenantId);
        // 更新页面绑定状态
        break;
    }
    return;
  }

  // ---- 生命周期事件（type 字段） ----
  switch (msg.type) {
    case 'terminal_state':
      console.log(`终端状态 [${msg.source || 'terminal'}]:`, msg.status);
      break;
    case 'terminal_online':
      console.log('🟢 终端已上线');
      break;
    case 'terminal_offline':
      console.log('🔴 终端已离线');
      break;
    case 'error':
      console.error('错误:', msg.message);
      break;
    default:
      console.log('终端消息:', msg);
  }
}

// ========== 4. 发送管理指令 ==========

// 方式 A：二进制帧
function sendCommand(keyId) {
  const buf = new ArrayBuffer(6);
  const view = new DataView(buf);
  view.setUint8(0, 0x02);
  view.setUint8(1, keyId);
  view.setUint8(2, 0x00);       // eventType=请求
  view.setUint16(3, 0x0000);
  view.setUint8(5, 0x00);
  ws.send(buf);
}

// 方式 B：文本 JSON
function sendAction(action) {
  ws.send(JSON.stringify({ action }));
}

// sendCommand(0x01);             // 重启
// sendAction('reboot');          // 等效
// sendAction('get_state');       // 主动查询

connect();
```

---

## 8. 手持终端接入参考（伪代码）

```
// ========== 连接（role=terminal） ==========
url = "ws://host:8086/management/{tenantId}/{terminalId}?token=jwt&role=terminal"
ws = WebSocket.connect(url)

// ========== 每 30 秒上报状态 ==========
every 30s:
    frame = [0x02, 0x00, 0x00, 0x00, 0x00, 0x00]   // TERMINAL_STATE
    // payload 可填入状态码：0=正常, 非0=异常
    ws.sendBinary(frame)

// 也可以上报 JSON 详情（会原样转发给 admin）
ws.sendText(JSON.stringify({
    "type": "terminal_state",
    "source": "terminal",
    "battery": 85,
    "cpu_usage": 32,
    "memory_free_mb": 512,
    "gps": {"lat": 39.9, "lon": 116.4}
}))

// ========== 收到管理指令 ==========
ws.onBinaryMessage(data):
    version   = data[0]   // 0x02
    keyId     = data[1]   // 0x01=REBOOT, 0x02=OTA, 0x03=CONFIG_UPDATE
    eventType = data[2]   // 0=请求

    if keyId == 0x01:
        executeReboot()
        ack = [0x02, 0x01, 0x01, 0x00, 0x00, 0x00]   // ACK
        ws.sendBinary(ack)

    if keyId == 0x02:
        startOTA()
        ack = [0x02, 0x02, 0x01, 0x00, 0x00, 0x00]
        ws.sendBinary(ack)

    if keyId == 0x03:
        applyConfig()
        ack = [0x02, 0x03, 0x01, 0x00, 0x00, 0x00]
        ws.sendBinary(ack)

// ========== 收到文本消息（admin 透传 + 绑定事件） ==========
ws.onTextMessage(data):
    msg = JSON.parse(data)

    // ---- 绑定事件（服务端主动推送，msgType 字段标识） ----
    if msg.msgType == "binding_request":
        // 有新的企业绑定请求，弹窗让用户确认/拒绝
        showBindingConfirmDialog(msg.requestId, msg.tenantId, msg.tenantName, msg.expiresAt)
        // 用户确认 → POST /api/terminal/binding/approve  {terminalId, requestId}
        // 用户拒绝 → POST /api/terminal/binding/reject   {terminalId, requestId}

    if msg.msgType == "binding_status":
        // 绑定状态变更（approve/reject/unbind 后收到）
        updateLocalBindingState(msg.status, msg.tenantId, msg.bindingInfo)
        if msg.status == "bound":
            persistBoundTenantId(msg.tenantId)       // 持久化绑定信息
            enableDeviceControl()                    // 放行设备列表与控制能力
        else:
            clearBoundTenantId()
            disableDeviceControl()

    // ---- 其他：admin 透传的自定义消息 ----
    else:
        handleCustomMessage(msg)

// ========== 断线指数退避重连 ==========
delay = 1s
ws.onClose():
    sleep(delay)
    reconnect()
    delay = min(delay * 2, 30s)
ws.onOpen():
    delay = 1s   // 重置
```


