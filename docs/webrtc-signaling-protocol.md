# WebRTC 信令转发服务 — 接入文档

> **版本**: v2.0 &nbsp;|&nbsp; **更新日期**: 2026-03-22 &nbsp;|&nbsp; **协议版本**: 0x02

---

## 1. 架构概述

### 1.1 核心变化（v1 → v2）

| 维度 | v1（旧） | v2（当前） |
|------|----------|-----------|
| 前端接入 | WebSocket | WebSocket ✅ |
| 设备接入 | WebSocket | **MQTT** ✅ |
| 信令下发路径 | WS → core-equipment → WS | WS → Redis Stream → message-engine → **MQTT** |
| 信令上行路径 | WS → core-equipment → WS | MQTT → message-engine → **Redis Stream → WS** |

### 1.2 完整架构

```
┌──────────────┐  WebSocket(JSON)  ┌─────────────────────────┐  Redis Stream  ┌──────────────────────┐  MQTT   ┌──────────────┐
│  前端(Browser)│◄─────────────────►│  core-equipment          │◄──────────────►│  message-engine     │◄───────►│  设备(URAN)  │
│              │ /ce/signaling/    │  WebRTCSignalWSHandler   │               │  CommandConsumerSvc  │         │              │
│              │ {tenantId}/{devId}│  RedisStreamConsumerSvc  │               │                      │         │              │
└──────┬───────┘                   └─────────────────────────┘         └──────────────────────┘         └──────┬───────┘
       │                                                                                                        │
       └──────────────────────────── WebRTC P2P 音视频流（协商完成后直连）──────────────────────────────────────┘
```

### 1.3 设计原则

- **前端** 通过 WebSocket 与 core-equipment 保持长连接
- **设备** 通过 MQTT 与云端通信，**不建立任何 WebSocket 连接**
- core-equipment 作为信令中枢，负责在 WebSocket 和 Redis Stream/MQTT 之间桥接
- message-engine 负责 Redis Stream ↔ MQTT 的最终转换与下发
- 信令通道（`SignalingSessionManager`）与设备控制通道（`WebSocketSessionManager`）**完全隔离**

---

## 2. 前端 WebSocket 连接

### 2.1 连接信息

| 项目 | 值 |
|------|-----|
| **协议** | WebSocket（`ws://` / `wss://`） |
| **端点** | `/ce/signaling/{tenantId}/{deviceId}` |
| **示例地址** | `ws://127.0.0.1:8081/ce/signaling/tenant001/device123?token=eyJhbGci...` |
| **服务端口** | `8081`（core-equipment 服务） |
| **鉴权方式** | query 参数 `token` 携带 JWT |
| **传输类型** | **文本帧**（JSON） |

### 2.2 URL 参数说明

| 参数 | 位置 | 必填 | 说明 |
|------|------|:----:|------|
| `tenantId` | path | ✅ | 租户 ID |
| `deviceId` | path | ✅ | 目标设备 ID |
| `token` | query | ✅ | JWT Token（握手鉴权） |

### 2.3 鉴权说明

- 握手阶段由 `WebSocketAuthInterceptor` 校验 JWT 签名及有效期
- 校验失败 → 握手被拒绝
- 校验通过 → `userId` 绑定到 session，core-equipment 按 `deviceId` 注册到 `SignalingSessionManager`

---

## 3. 消息协议

### 3.1 前端 → 服务端（上行）

前端通过 WebSocket 发送 JSON 文本帧：

```json
{
  "type": "offer | answer | candidate",
  "targetId": "device001",
  "channelId": "cyberdog_main",
  "payload": { ... }
}
```

| 字段 | 类型 | 必填 | 说明 |
|------|------|:----:|------|
| `type` | `String` | ✅ | 信令类型：`offer` / `answer` / `candidate` |
| `targetId` | `String` | ✅ | 目标设备 ID（`deviceId`） |
| `channelId` | `String` | ⬜ | WebRTC 通道 ID，默认 `"cyberdog_main"` |
| `payload` | `Object` | ✅ | 信令负载：SDP 描述或 ICE Candidate |

**payload 示例 — offer/answer：**
```json
{
  "type": "offer",
  "sdp": "v=0\r\no=- 123456789 2 IN IP4 127.0.0.1\r\n..."
}
```

**payload 示例 — candidate：**
```json
{
  "candidate": "candidate:1 1 UDP 2130706431 192.168.1.1 54321 typ host",
  "sdpMid": "0",
  "sdpMLineIndex": 0
}
```

### 3.2 服务端 → 前端（下行）

服务端通过 WebSocket 推送 JSON 文本帧，来源为设备 MQTT 上行信令：

```json
{
  "type": "offer | answer | candidate",
  "from": "device001",
  "channelId": "cyberdog_main",
  "payload": { ... }
}
```

| 字段 | 类型 | 说明 |
|------|------|------|
| `type` | `String` | 信令类型（与设备上报一致） |
| `from` | `String` | 信令来源（`deviceId`） |
| `channelId` | `String` | WebRTC 通道 ID |
| `payload` | `Object` | 信令负载（原样转发设备上报的 signal 对象） |

---

## 4. 完整信令流程

### 4.1 云端发 Offer（aiortc 模式：前端主导协商）

```
前端 (tenantId=T1)               core-equipment              message-engine            设备 (deviceId=D1)
      │                                │                            │                        │
      │  ① WS 连接                     │                            │                        │
      │  /ce/signaling/T1/D1?token=xx │                            │                        │
      │──────────────────────────────►│                            │                        │
      │                                │  注册 session(deviceId=D1) │                        │
      │                                │                            │                        │
      │  ② 发送 Offer                  │                            │                        │
      │  {type:"offer",                │                            │                        │
      │   targetId:"D1",              │                            │                        │
      │   channelId:"front_cam",      │                            │                        │
      │   payload:{type,sdp}}         │                            │                        │
      │──────────────────────────────►│                            │                        │
      │                                │  ③ 发到 Redis Stream       │                        │
      │                                │  stream: webrtc-signal     │                        │
      │                                │  key: D1                   │                        │
      │                                │  {type,from:T1,            │                        │
      │                                │   channelId,payload}       │                        │
      │                                │──────────────────────────►│                        │
      │                                │                            │  ④ 构建 MQTT 下行       │
      │                                │                            │  media_ctrl msg        │
      │                                │                            │  topic: /oivs/T1/D1/down│
      │                                │                            │  {msg_type:"media_ctrl",│
      │                                │                            │   channel_id:"front_cam"│
      │                                │                            │   signal_json:"{...}"}  │
      │                                │                            │───────────────────────►│
      │                                │                            │                        │
      │                                │                            │  ⑤ 设备生成 Answer       │
      │                                │                            │  MQTT 上行 uplink_data  │
      │                                │                            │  topic: /oivs/T1/D1/up │
      │                                │                            │◄───────────────────────│
      │                                │                            │                        │
      │                                │  ⑥ 转发到 Redis Stream      │                        │
      │                                │  stream: MEDIA_CTRL_UPLINK │                        │
      │                                │◄──────────────────────────│                        │
      │                                │                            │                        │
      │  ⑦ 推送 Answer                  │                            │                        │
      │  {type:"answer",               │                            │                        │
      │   from:"D1",                  │                            │                        │
      │   channelId:"front_cam",      │                            │                        │
      │   payload:{type,sdp}}         │                            │                        │
      │◄──────────────────────────────│                            │                        │
      │                                │                            │                        │
      │  ⑧ ICE Candidate 交换（双向）   │                            │                        │
      │  前端→设备 / 设备→前端          │                            │                        │
      │  （流程同上，type="candidate"） │                            │                        │
      │◄─────────────────────────────►│◄──────────────────────────►│◄──────────────────────►│
      │                                │                            │                        │
      │  ✅ WebRTC P2P 连接建立         │                            │                        │
      │◄═══════════════════════════════════════════════════════════════════════════════════►│
```

### 4.2 设备发 Offer（桥接模式：设备主导协商）

```
前端 (tenantId=T1)               core-equipment              message-engine            设备 (deviceId=D1)
      │                                │                            │                        │
      │  ① WS 连接（同上）              │                            │                        │
      │──────────────────────────────►│                            │                        │
      │                                │                            │                        │
      │  ② 发送启动指令                 │                            │                        │
      │  {type:"offer",                │                            │                        │
      │   channelId:"cyberdog_main",  │                            │                        │
      │   payload:{type:"offer",      │                            │                        │
      │   sdp:""}}  (空 SDP 触发设备生成) │                          │                        │
      │──────────────────────────────►│                            │                        │
      │                                │  ③ Redis Stream → MQTT 下发 │                        │
      │                                │  (signal_json = 空 Offer)  │                        │
      │                                │──────────────────────────►│───────────────────────►│
      │                                │                            │                        │
      │                                │                            │  ④ 设备生成 Offer        │
      │                                │                            │  MQTT 上行 uplink_data  │
      │                                │                            │◄───────────────────────│
      │                                │◄──────────────────────────│                        │
      │  ⑤ ��送 Offer                  │                            │                        │
      │  {type:"offer",from:"D1",...} │                            │                        │
      │◄──────────────────────────────│                            │                        │
      │                                │                            │                        │
      │  ⑥ 前端生成 Answer 发回         │                            │                        │
      │  {type:"answer",              │                            │                        │
      │   channelId:"cyberdog_main"}  │                            │                        │
      │──────────────────────────────►│──────────────────────────►│─────��──────────────���──►│
      │                                │                            │                        │
      │  ⑦ ICE 交换 → P2P 建立         │                            │                        │
```

---

## 5. MQTT 消息格式

### 5.1 下行（云端 → 设备）

路径：`core-equipment → Redis Stream(stream:webrtc-signal) → message-engine → MQTT`

MQTT Topic：`/oivs/{tenantId}/{deviceId}/down`

```json
{
  "msg_type": "media_ctrl",
  "msg_version": "1.0",
  "device_id": "device_001",
  "timestamp_ms": 0,
  "action": "start",
  "protocol": "webrtc",
  "channel_id": "cyberdog_main",
  "signal_json": "{\"type\":\"offer\",\"sdp\":\"v=0\\r\\n...\"}"
}
```

| 字段 | 值 | 说明 |
|------|-----|------|
| `msg_type` | `"media_ctrl"` | 固定值 |
| `action` | `"start"` \| `"stop"` | 开始/停止通道 |
| `channel_id` | 前端传入的 `channelId` | 通道标识 |
| `signal_json` | JSON 字符串 | 包含 `type` + SDP / candidate 字段 |

**signal_json 展开示例 — offer：**
```json
{"type":"offer","sdp":"v=0\r\n..."}
```

**signal_json 展开示例 — candidate：**
```json
{"type":"candidate","candidate":"candidate:...","sdpMid":"0","sdpMLineIndex":0}
```

### 5.2 上行（设备 → 云端）

MQTT Topic：`/oivs/{tenantId}/{deviceId}/up` 或设备级上行通道

```json
{
  "msg_type": "uplink_data",
  "msg_version": "1.0",
  "device_id": "device_001",
  "source_pkg": "uran_media",
  "data_type": "media_signal",
  "timestamp_ns": 1741564800000000000,
  "payload": "{\"channel_id\":\"cyberdog_main\",\"signal\":{\"type\":\"answer\",\"sdp\":\"v=0\\r\\n...\"}}"
}
```

| 字段 | 说明 |
|------|------|
| `msg_type` | `"uplink_data"` — message-engine 路由到 Redis Stream MEDIA_CTRL_UPLINK |
| `data_type` | `"media_signal"` — core-equipment 识别为信令消息 |
| `payload` | JSON 字符串，包含 `channel_id` + `signal` 对象 |

**payload 解码后：**
```json
{
  "channel_id": "cyberdog_main",
  "signal": {
    "type": "answer",
    "sdp": "v=0\r\n..."
  }
}
```

---

## 6. 各层处理逻辑详解

### 6.1 core-equipment — WebRTCSignalWebSocketHandler

**职责**：管理前端 WebSocket 连接，将前端信令转发到 Redis Stream。

```
前端上行 → 解析 WebRTCFromOutsideMessage
          → 构建 WebRTCToMessage(type, from=tenantId, channelId, payload)
          → RemoteServiceClient.sentSignalMessage(deviceId, json)
          → Redis Stream: stream:webrtc-signal (key=deviceId)
```

**Session 管理**：
- 连接建立 → 按 `deviceId` 注册到 `SignalingSessionManager`
- 连接关闭 → 按 `deviceId` 移除

> ⚠️ v2 仅前端连接 WebSocket，`tenantId` **不再**作为 key 注册到 SignalingSessionManager（v1 双端注册逻辑已移除）

### 6.2 message-engine — CommandConsumerService.onSignalCommandRequest

**职责**：消费 Redis Stream 信令消息，构建 `media_ctrl` 下行帧通过 MQTT 发给设备。

```
Redis Stream 消费(key=deviceId, value=WebRTCToMessage JSON)
  → 提取 from(=tenantId), channelId, type, payload
  → 构建 signal_json = {type, ...payload 展开字段}
  → 构建 WebRTCMessageDownLink
  → MQTT publish 到 /oivs/{tenantId}/{deviceId}/down
```

**关键字段映射：**

| Redis Stream 消息字段 | MQTT 下行字段 | 说明 |
|--------------|-------------|------|
| `from` | topic 中的 `tenantId` | MQTT 路由路径 |
| `channelId` | `channel_id` | 通道 ID |
| `type` + `payload.*` | `signal_json` | 信令内容序列化为字符串 |

### 6.3 message-engine — MqttUpstreamListener.routeMessage

**职责**：将设备 MQTT 上行 `uplink_data(data_type=media_signal)` 路由到 Redis Stream。

```
MQTT 上行 → routeMessage()
  → 解析 msg_type = "uplink_data", data_type = "media_signal"
  → streamPublisher.publish(STREAM_DEVICE_MEDIA_CTRL_UPLINK, deviceId, payload)
```

### 6.4 core-equipment — RedisStreamConsumerService.onDeviceMediaControl

**职责**：消费设备上行信令，解析后通过 WebSocket 推送给前端。

```
Redis Stream 消费(STREAM_DEVICE_MEDIA_CTRL_UPLINK)
  → 解析外层: device_id, payload(JSON字符串)
  → 解析 payload: channel_id, signal.type, signal.{sdp|candidate...}
  → 构建 WebRTCToMessage(type, from=deviceId, channelId, payload=signal)
  → SignalingSessionManager.sendText(deviceId, json)
  → 推送给所有监听该 deviceId 的前端 WebSocket 会话
```

---

## 7. 数据模型

### 7.1 WebRTCFromOutsideMessage（前端上行）

```java
public class WebRTCFromOutsideMessage {
    String type;                  // "offer" | "answer" | "candidate"
    String targetId;              // 目标 deviceId（v2 固定为设备）
    String channelId;             // WebRTC 通道 ID，如 "cyberdog_main"
    Map<String, Object> payload;  // SDP 或 ICE Candidate
}
```

### 7.2 WebRTCToMessage（Redis Stream 传输 / 服务端推前端）

```java
public class WebRTCToMessage {
    String type;                  // "offer" | "answer" | "candidate"
    String from;                  // 来源方标识（tenantId 或 deviceId）
    String channelId;             // WebRTC 通道 ID
    Map<String, Object> payload;  // 信令负载
}
```

### 7.3 WebRTCMessageDownLink（MQTT 下行）

```java
public class WebRTCMessageDownLink {
    String msg_type;    // 固定 "media_ctrl"
    String msg_version; // "1.0"
    String device_id;   // 目标 deviceId
    Integer timestamp_ms;
    String action;      // "start" | "stop"
    String protocol;    // "webrtc"
    String channel_id;  // 通道 ID
    String signal_json; // 信令 JSON 字符串（含 type 字段）
}
```

---

## 8. 通道 ID（channelId）说明

| 通道 ID | 模式 | 说明 |
|---------|------|------|
| `front_cam` | aiortc 模式 | 设备自身生成 PeerConnection，**设备等待云端 Offer** |
| `cyberdog_main` | 桥接模式 | 设备桥接 `image_transmission` 服务，**云端等待设备 Offer** |

**aiortc 模式**：前端发 Offer → 设备回 Answer → ICE 交换  
**桥接模式**：前端发启动指令（或空 Offer）→ 设备生成 Offer → 前端回 Answer → ICE 交换

> 前端可以不传 `channelId`，此时默认使用 `"cyberdog_main"`（桥接模式）。

---

## 9. 前端接入示例

### 9.1 建立信令连接

```javascript
const tenantId = 'tenant001';
const deviceId = 'device123';
const token    = 'eyJhbGci...';
const channelId = 'cyberdog_main'; // 或 'front_cam'

const ws = new WebSocket(
  `wss://your-domain.com/ce/signaling/${tenantId}/${deviceId}?token=${token}`
);

const pc = new RTCPeerConnection({
  iceServers: [{ urls: 'stun:stun.l.google.com:19302' }]
});
```

### 9.2 接收设备下行信令

```javascript
ws.onmessage = async (event) => {
  const msg = JSON.parse(event.data);
  // msg.type: "offer" | "answer" | "candidate"
  // msg.from: deviceId
  // msg.channelId: 通道 ID
  // msg.payload: SDP 或 ICE Candidate

  switch (msg.type) {
    case 'offer':
      // 桥接模式：设备发来 Offer，前端生成 Answer
      await pc.setRemoteDescription(new RTCSessionDescription(msg.payload));
      const answer = await pc.createAnswer();
      await pc.setLocalDescription(answer);
      ws.send(JSON.stringify({
        type: 'answer',
        targetId: deviceId,
        channelId: msg.channelId,
        payload: answer
      }));
      break;

    case 'answer':
      // aiortc 模式：设备回复 Answer
      await pc.setRemoteDescription(new RTCSessionDescription(msg.payload));
      break;

    case 'candidate':
      await pc.addIceCandidate(new RTCIceCandidate(msg.payload));
      break;
  }
};
```

### 9.3 发送 Offer（aiortc 模式，前端主导）

```javascript
pc.onicecandidate = (event) => {
  if (event.candidate) {
    ws.send(JSON.stringify({
      type: 'candidate',
      targetId: deviceId,
      channelId: channelId,
      payload: {
        candidate: event.candidate.candidate,
        sdpMid: event.candidate.sdpMid,
        sdpMLineIndex: event.candidate.sdpMLineIndex
      }
    }));
  }
};

async function startAiortcCall() {
  const offer = await pc.createOffer();
  await pc.setLocalDescription(offer);
  ws.send(JSON.stringify({
    type: 'offer',
    targetId: deviceId,
    channelId: 'front_cam',
    payload: { type: offer.type, sdp: offer.sdp }
  }));
}
```

### 9.4 启动桥接模式（cyberdog_main）

```javascript
// 桥接模式：发送空 payload 触发设备生成 Offer
// 服务端会构建 media_ctrl start 下发给设备，设备响应后通过 MQTT 上报 Offer
ws.send(JSON.stringify({
  type: 'offer',
  targetId: deviceId,
  channelId: 'cyberdog_main',
  payload: {}
}));
```

### 9.5 停止 WebRTC 通道

> 当前版本停止通道需手动关闭 WebSocket 连接，或由后端扩展 `type="stop"` 支持（待实现）。

---

## 10. Session 管理与生命周期

### 10.1 连接建立

1. 前端发起 WebSocket 握手 → `WebSocketAuthInterceptor` 校验 JWT
2. 握手通过 → `afterConnectionEstablished` 解析 URI 中的 `tenantId` + `deviceId`
3. 以 `deviceId` 为 key 注册到 `SignalingSessionManager`
4. 记录 session 上下文（tenantId、deviceId）

### 10.2 消息路由

| 方向 | 处理者 | 动作 |
|------|--------|------|
| 前端 → 设备 | `WebRTCSignalWebSocketHandler` | 解析 → 封装 `WebRTCToMessage` → Redis Stream |
| 设备 → 前端 | `RedisStreamConsumerService` | Redis Stream 消费 → 解析MQTT上行payload → `SignalingSessionManager.sendText(deviceId)` |

### 10.3 连接关闭

1. `afterConnectionClosed` 触发
2. 按 `deviceId` 从 `SignalingSessionManager` 移除 session
3. 日志记录

---

## 11. 错误处理

| 场景 | 行为 |
|------|------|
| JWT 缺失或无效 | 握手阶段拒绝连接 |
| URI 缺少 tenantId / deviceId | 服务端主动关闭连接（`CloseStatus.BAD_DATA`） |
| 前端 JSON 解析失败 | 记录 ERROR，消息丢弃 |
| MQTT 下发失败 | 记录 ERROR，消息丢弃（不重试） |
| 设备上行 payload 缺失 signal 字段 | 记录 WARN，消息丢弃 |
| deviceId 无在线前端 session | `SignalingSessionManager.sendText` 静默丢弃，记录 DEBUG |
| channelId 为空 | 默认使用 `"cyberdog_main"` |

---

## 12. Redis Stream 一览

| Stream 常量 | Stream Key | 方向 | 生产者 | 消费者 |
|-----------|-----------|------|--------|--------|
| `STREAM_WEBRTC_SIGNAL` | `stream:webrtc-signal` | 云→设备 | core-equipment | message-engine |
| `STREAM_DEVICE_MEDIA_CTRL_UPLINK` | `stream:device-media-ctrl-uplink` | 设备→云 | message-engine | core-equipment |

