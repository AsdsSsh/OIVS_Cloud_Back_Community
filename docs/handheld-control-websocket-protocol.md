# 手持终端运控 WebSocket 接入文档

> **协议版本**：v0x01 &nbsp;|&nbsp; **服务**：handheld-terminal（端口 8080）

---

## 1. 概述

手持终端通过此 WebSocket 向指定设备下发运控指令。

```
┌────────────┐  Binary WS (v0x01)   ┌─────────────────────┐  Redis Stream  ┌──────────────────┐  MQTT  ┌────────┐
│  手持终端   │ ──────────────────→  │  handheld-terminal  │ ─────────────→ │ message-engine  │ ─────→ │  设备  │
│  (操控端)  │  6 字节二进制帧        │  decode + map       │               │                  │        │        │
└────────────┘                       └─────────────────────┘               └──────────────────┘        └────────┘
```

> **设备状态回调** ：设备回调未完成。
> 设备实时状态请通过 `/management/...` WebSocket 获取。

---

## 2. 连接信息

| 项目 | 值 |
|------|------|
| **协议** | `ws://` / `wss://` |
| **路径** | `hd/control/{tenantId}/{terminalId}/{deviceId}` |
| **鉴权** | Query 参数 `token=<JWT>` |
| **端口** | `8080` |
| **消息格式** | 纯二进制（6 字节帧） |
| **字节序** | **大端（Big-Endian）** |

### 完整连接示例

```
ws://127.0.0.1:8080/hd/control/tenant-001/HANDHELD_ABC123/device_001?token=eyJhbGci...
```

### 路径参数

| 参数 | 说明 | 示例 |
|------|------|------|
| `tenantId` | 租户 ID | `tenant-001` |
| `terminalId` | 手持终端 ID（注册时返回） | `HANDHELD_ABC123` |
| `deviceId` | 目标设备 ID | `device_001` |

> `terminalId` 用于日志追溯（记录是哪台终端在操控），**不影响指令路由**，指令始终发往 `deviceId`。

### 鉴权

握手时服务端校验 `?token=<JWT>`，失败直接拒绝（HTTP 403）。  
Token 来自 `POST /terminal/terminal/register` 返回的 `token` 字段。

---

## 3. 二进制帧格式（v0x01，固定 6 字节）

```
┌──────────┬──────────┬───────────┬─────────────────┬──────────┐
│ version  │  keyId   │ eventType │  analogValue    │  speed   │
│  1 byte  │  1 byte  │  1 byte   │  2 bytes (BE)   │  1 byte  │
│ offset 0 │ offset 1 │ offset 2  │ offset 3 ~ 4    │ offset 5 │
└──────────┴──────────┴───────────┴─────────────────┴──────────┘
```

| 字段 | 类型 | 说明 |
|------|------|------|
| `version` | uint8 | 固定 `0x01` |
| `keyId` | uint8 | 按键 / 指令类型（见下表） |
| `eventType` | uint8 | `0` = 按下（Press），`1` = 释放（Release） |
| `analogValue` | uint16 BE | 摇杆模拟量，`0~65535`（`32768` = 中位零点）；方向键填 `0` |
| `speed` | uint8 | 速度档位 `0~255`，后端归一化为 `0.0~5.0`；摇杆/动作指令填 `0` |

---

## 4. keyId 映射表

### 4.1 方向键（speed 控制大小）

| keyId | 名称 | 效果 |
|:-----:|------|------|
| `0x01` | 前进 | `linear_vel_x = +speed` |
| `0x02` | 后退 | `linear_vel_x = -speed` |
| `0x03` | 左转 | `angular_vel_z = +speed` |
| `0x04` | 右转 | `angular_vel_z = -speed` |
| `0x05` | 上升 | `linear_vel_z = +speed` |
| `0x06` | 下降 | `linear_vel_z = -speed` |

> `speed` 归一化公式：`实际速度 = speed / 255.0 × 5.0`（范围 0.0 ~ 5.0）

### 4.2 摇杆（analogValue 控制大小）

| keyId | 名称 | 效果 |
|:-----:|------|------|
| `0x10` | 左摇杆 X | `linear_vel_y = normalize(analogValue)` |
| `0x11` | 左摇杆 Y | `linear_vel_x = normalize(analogValue)` |
| `0x12` | 右摇杆 X | `target_yaw = normalize(analogValue)` |
| `0x13` | 右摇杆 Y | `target_pitch = normalize(analogValue)` |

> `analogValue` 归一化公式：`value = (analogValue - 32768) / 32767`（范围 -1.0 ~ +1.0）

### 4.3 动作指令

| keyId | 名称 | 效果 | 说明 |
|:-----:|------|------|------|
| `0x30` | 停止 | `action = "stop"` | 停止运动 |
| `0x31` | 紧急停止 | `action = "emergency_stop"` | 立即停止 |
| `0x32` | 起飞 | `action = "takeoff"` | 无人机 |
| `0x33` | 降落 | `action = "land"` | 无人机 |
| `0x34` | 返航 | `action = "return_home"` | 无人机 |
| `0x35` | 站立 | `action = "stand"` | CyberDog |
| `0x36` | 坐下 | `action = "sit"` | CyberDog |

### 4.4 analogValue / speed 使用约定

| 场景 | analogValue | speed |
|------|:-----------:|:-----:|
| 方向键 `0x01~0x06` | `0` | `1~255` |
| 摇杆 `0x10~0x13` | `0~65535` | `0` |
| 动作指令 `0x30~0x36` | `0` | `0` |

---

## 5. eventType 与超时机制

| eventType | 含义 | 后端行为 |
|:---------:|------|----------|
| `0` (Press) | 按键按下 / 摇杆偏移 | 发送运控指令；启动 **10s 超时计时器** |
| `1` (Release) | 按键释放 / 摇杆回中 | 发送全零速指令（停止）；取消计时器 |

### 超时自动释放

> 按下后 **10 秒内未收到 Release** → 后端自动复位该按键，并向该 `deviceId` 的所有会话**广播一帧 Release 消息**。

客户端应：
1. 按键松开时**必须发送 Release 帧**
2. 长按超过 10s 时，每隔 ~8s 重发一次 Press 帧刷新计时器
3. 监听后端推送的 Release 帧，同步 UI 状态

---

## 6. 数据流

```
手持终端                      handheld-terminal:8086                message-engine              设备
   │                                    │                                  │                      │
   │── Press(0x01, speed=128) ─────────>│                                  │                      │
   │                                    │  decode → MoveCommand            │                      │
   │                                    │  linear_vel_x = +2.51            │                      │
   │                                    │── Redis Stream (STREAM_MOVE_CMD) →│                      │
   │                                    │                                  │── MQTT /oivs/... ───>│
   │                                    │                                  │                      │
   │── Release(0x01) ──────────────────>│                                  │                      │
   │                                    │  decode → MoveCommand            │                      │
   │                                    │  linear_vel_x = 0                │                      │
   │                                    │── Redis Stream ──────────────────>│                     │
   │                                    │                                  │── MQTT ─────────────>│
   │                                    │                                  │                      │
   │── Press(0x32, OTA) ───────────────>│  action = "takeoff"              │                      │
   │                                    │── Redis Stream ──────────────────>│                     │
   │                                    │                                  │── MQTT ─────────────>│
   │                                    │                                  │                      │
   │   (网络中断，Release 丢失)          │  10s 超时...                     │                      │
   │<── Release(0x32) 自动广播 ─────────│── Redis Stream (全零速) ─────────>│                     │
```

---

## 7. 接入代码参考（JavaScript）

```javascript
const tenantId   = 'tenant-001';
const terminalId = 'HANDHELD_ABC123';
const deviceId   = 'device_001';
const token      = 'eyJhbGci...';

// ========== 1. 建立连接 ==========
let ws;
let reconnectDelay = 1000;
const MAX_DELAY = 30000;

function connect() {
  ws = new WebSocket(
    `ws://127.0.0.1:8086/control/${tenantId}/${terminalId}/${deviceId}?token=${token}`
  );
  ws.binaryType = 'arraybuffer'; // ⚠️ 必须设置

  ws.onopen  = () => { console.log('控制 WS 已连接'); reconnectDelay = 1000; };
  ws.onclose = () => {
    pressedKeys.clear();
    console.log(`断线，${reconnectDelay / 1000}s 后重连...`);
    setTimeout(() => { connect(); reconnectDelay = Math.min(reconnectDelay * 2, MAX_DELAY); }, reconnectDelay);
  };
  ws.onerror = (e) => console.error('WS 错误', e);
  ws.onmessage = onMessage;
}

// ========== 2. 发送控制帧 ==========
function sendControl(keyId, eventType, analogValue = 0, speed = 0) {
  if (ws.readyState !== WebSocket.OPEN) return;
  const buf  = new ArrayBuffer(6);
  const view = new DataView(buf);
  view.setUint8(0, 0x01);          // version
  view.setUint8(1, keyId);
  view.setUint8(2, eventType);
  view.setUint16(3, analogValue);  // 大端
  view.setUint8(5, speed);
  ws.send(buf);
}

// ========== 3. 接收后端推送（超时自动释放帧） ==========
const pressedKeys = new Set();

function onMessage(event) {
  if (!(event.data instanceof ArrayBuffer)) return;
  const view      = new DataView(event.data);
  const keyId     = view.getUint8(1);
  const eventType = view.getUint8(2);

  // 后端超时广播 Release → 同步 UI
  if (eventType === 1) {
    pressedKeys.delete(keyId);
    updateUI(keyId, false);
  }
}

// ========== 4. 键盘绑定（50ms 重发） ==========
const KEY_MAP = {
  KeyW: 0x01, KeyS: 0x02, KeyA: 0x03, KeyD: 0x04,
  KeyU: 0x05, KeyO: 0x06,
};
let currentSpeed = 128; // 当前速度档（0~255）
const repeatIntervals = new Map(); // keyId → intervalId

document.addEventListener('keydown', (e) => {
  const keyId = KEY_MAP[e.code];
  if (!keyId || pressedKeys.has(keyId)) return;
  pressedKeys.add(keyId);
  sendControl(keyId, 0, 0, currentSpeed); // 立即发送 Press
  // 每 50ms 重发 Press（保证平滑控制 + 刷新超时计时器）
  const intervalId = setInterval(() => sendControl(keyId, 0, 0, currentSpeed), 50);
  repeatIntervals.set(keyId, intervalId);
  updateUI(keyId, true);
});
document.addEventListener('keyup', (e) => {
  const keyId = KEY_MAP[e.code];
  if (!keyId) return;
  pressedKeys.delete(keyId);
  clearInterval(repeatIntervals.get(keyId)); // 停止重发
  repeatIntervals.delete(keyId);
  sendControl(keyId, 1, 0, 0); // Release
  updateUI(keyId, false);
});

// ========== 5. 动作指令 ==========
function sendAction(keyId) {
  sendControl(keyId, 0, 0, 0); // 动作指令只发 Press，speed=0
}
// 例：sendAction(0x32) → 起飞
//     sendAction(0x31) → 紧急停止

// ========== 6. 摇杆 ==========
function sendStick(keyId, rawValue) {
  // rawValue: Gamepad axes 值，范围 -1 ~ +1
  const analogValue = Math.round((rawValue + 1) * 32767.5);
  sendControl(keyId, 0, analogValue, 0); // speed=0 摇杆不用
}
// 例：sendStick(0x10, gamepad.axes[0]) → 左摇杆 X

// ========== 7. 速度档调节 ==========
// HTML: <input type="range" min="0" max="255" value="128" id="speed">
document.getElementById('speed').addEventListener('input', (e) => {
  currentSpeed = parseInt(e.target.value);
  // 显示：(currentSpeed / 255 * 5).toFixed(2) m/s
});

connect();

function updateUI(keyId, pressed) { /* 更新按键高亮 */ }
```

---

## 8. 接入代码参考（Android / Kotlin）

```kotlin
// ========== 1. 建立连接 ==========
val url = "ws://host:8086/control/$tenantId/$terminalId/$deviceId?token=$token"
val client = OkHttpClient()
val request = Request.Builder().url(url).build()

var reconnectDelay = 1000L
val maxDelay = 30_000L

val listener = object : WebSocketListener() {
    override fun onOpen(ws: WebSocket, response: Response) {
        reconnectDelay = 1000L
        Log.d("WS", "控制 WS 已连接")
    }
    override fun onMessage(ws: WebSocket, bytes: ByteString) {
        // 解析后端推送的自动释放帧
        val keyId     = bytes[1].toInt() and 0xFF
        val eventType = bytes[2].toInt() and 0xFF
        if (eventType == 1) {
            // 超时自动释放，同步 UI
            runOnUiThread { updateKeyUI(keyId, pressed = false) }
        }
    }
    override fun onClosed(ws: WebSocket, code: Int, reason: String) {
        scheduleReconnect()
    }
    override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
        scheduleReconnect()
    }
    fun scheduleReconnect() {
        Handler(Looper.getMainLooper()).postDelayed({ connect() }, reconnectDelay)
        reconnectDelay = minOf(reconnectDelay * 2, maxDelay)
    }
}
var ws = client.newWebSocket(request, listener)

// ========== 2. 发送控制帧 ==========
fun sendControl(keyId: Int, eventType: Int, analogValue: Int = 0, speed: Int = 0) {
    val buf = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
    buf.put(0x01.toByte())              // version
    buf.put(keyId.toByte())
    buf.put(eventType.toByte())
    buf.putShort(analogValue.toShort())
    buf.put(speed.toByte())
    ws.send(ByteString.of(*buf.array()))
}

// ========== 3. 方向键 ==========
fun pressKey(keyId: Int, speed: Int = 128) = sendControl(keyId, 0, 0, speed)
fun releaseKey(keyId: Int)                 = sendControl(keyId, 1, 0, 0)

// ========== 4. 摇杆 ==========
fun sendStick(keyId: Int, axisValue: Float) {
    val analog = ((axisValue + 1f) * 32767.5f).toInt().coerceIn(0, 65535)
    sendControl(keyId, 0, analog, 0)
}

// ========== 5. 动作指令 ==========
fun sendAction(keyId: Int) = sendControl(keyId, 0, 0, 0)
```

---

## 9. 帧速率建议

| 场景 | 建议频率 | 说明 |
|------|:--------:|------|
| 方向键（按住） | `50ms` 一帧 | 持续重发 Press，保证平滑控制并刷新超时计时器 |
| 摇杆 | `50~100ms` 一帧 | 持续上报偏移量 |
| 动作指令 | 单次发送 | Press 后无需 Release |

> **超时保护**：后端为每个按键维护 10s 超时计时器。收到 Press 重置计时器，10s 无消息则自动发 Release。  
> 方向键按住时每 50ms 重发 Press 即可保证不触发超时。

---

## 10. 与 core-equipment 控制 WS 的区别

| | **handheld-terminal** `:8086/control/...` | **core-equipment** `:8081/control/...` |
|---|---|---|
| **路径** | `/{tenantId}/{terminalId}/{deviceId}` | `/{tenantId}/{deviceId}` |
| **使用方** | 手持终端设备 | 前端管理面板（PC 浏览器） |
| **协议** | v0x01，完全相同 | v0x01 |
| **状态回推** | ❌ 无（纯单向下行） | ✅ 每 500ms 推送设备状态 |
| **发布通知** | 连接时通知 message-engine 订阅设备 MQTT Topic | 同左 |

---

## 11. 快速参考

```
场景                    │ keyId │ eventType │ analogValue │ speed
────────────────────────┼───────┼───────────┼─────────────┼──────
前进（速度档 128）       │ 0x01  │ 0         │ 0           │ 128
停止前进                │ 0x01  │ 1         │ 0           │ 0
左摇杆 X 偏移（右推满）  │ 0x10  │ 0         │ 65535       │ 0
左摇杆 X 回中           │ 0x10  │ 0         │ 32768       │ 0
起飞                    │ 0x32  │ 0         │ 0           │ 0
紧急停止                │ 0x31  │ 0         │ 0           │ 0
CyberDog 站立           │ 0x35  │ 0         │ 0           │ 0
CyberDog 坐下           │ 0x36  │ 0         │ 0           │ 0
```

