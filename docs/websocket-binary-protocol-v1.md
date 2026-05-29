# 设备控制 WebSocket 二进制协议 V1 — 前端接入文档

> **协议版本**: V1（version=`0x01`）&nbsp;|&nbsp; **帧大小**: 6 字节 &nbsp;|&nbsp; **更新日期**: 2026-03-26
>
> ⚠️ V1 为旧版协议，仍然兼容。新接入建议使用 [V2 协议](websocket-binary-protocol-v2.md)。

---

## 1. 连接信息

| 项目 | 值 |
|------|-----|
| **协议** | WebSocket（`ws://` / `wss://`） |
| **端点** | `/ce/control/{tenantId}/{deviceId}?token=jwt` |
| **示例地址** | `ws://127.0.0.1:8080/ce/control/tenant001/device123?token=eyJhbGci...` |
| **服务端口** | `8080`（core-equipment 服务） |
| **鉴权方式** | query 参数 `token` 携带 JWT（与登录接口返回的 token 一致） |
| **传输类型** | **二进制帧**（`ArrayBuffer`） |
| **字节序** | **大端（Big-Endian）** — 与 JavaScript `DataView` 默认一致 |

### 1.1 URL 参数说明

| 参数 | 位置 | 必填 | 说明 |
|------|------|:----:|------|
| `tenantId` | path | ✅ | 租户 ID |
| `deviceId` | path | ✅ | 设备 ID |
| `token` | query | ✅ | JWT Token（登录接口返回） |

### 1.2 鉴权说明

> WebSocket 握手阶段不支持自定义 HTTP Header（浏览器限制），因此 **JWT 通过 URL query 参数传递**。
>
> - 握手时服务端校验 `token` 的签名和有效期
> - 校验失败 → **握手直接被拒绝**（HTTP 403），不会建立 WebSocket 连接
> - 校验通过 → `userId` 被绑定到该 session，后续所有消息都可追溯操作人

---

## 2. 帧格式

每帧固定 **6 字节**，无任何分隔符或长度前缀，解析时按偏移量直接读取。

```
┌──────────┬──────────┬───────────┬─────────────────┬──────────┐
│ version  │  keyId   │ eventType │  analogValue    │  speed   │
│  1 byte  │  1 byte  │  1 byte   │  2 bytes (BE)   │  1 byte  │
│ offset 0 │ offset 1 │ offset 2  │ offset 3~4      │ offset 5 │
└──────────┴──────────┴───────────┴─────────────────┴──────────┘
```

| 偏移 (byte) | 字段 | 类型 | 长度 | 说明 |
|:-----------:|------|------|:----:|------|
| 0 | `version` | uint8 | 1 | 协议版本，固定 `0x01` |
| 1 | `keyId` | uint8 | 1 | 按键 / 指令 ID，范围 `0x00 ~ 0xFF` |
| 2 | `eventType` | uint8 | 1 | `0` = 按下（Press），`1` = 释放（Release） |
| 3 ~ 4 | `analogValue` | uint16 | 2 | 摇杆 / 模拟量值，范围 `0 ~ 65535`（大端序） |
| 5 | `speed` | uint8 | 1 | 固定速度档位（`0 ~ 255`），后端归一化为 `0.0 ~ 5.0` |

> **V1 局限**：一帧只能携带一个 keyId，无法在同一帧中表达"前进 + 左转"等多方向组合。

### 2.1 speed 字段说明

- 取值范围：`0 ~ 255`
- 后端归一化公式：`实际速度 = speed / 255.0 × 5.0`
- 对**方向键**（keyId `0x01`~`0x08`）生效
- 对**摇杆**（keyId `0x10`~`0x13`）不生效，摇杆由 `analogValue` 决定
- 对**动作指令**（keyId `0x30`~`0x36`）及**功能键**不生效

| speed 值 | 归一化速度 | 说明 |
|:--------:|:---------:|------|
| `0` | `0.0` | 停止 |
| `51` | `≈1.0` | 低速 |
| `128` | `≈2.51` | 中速 |
| `255` | `5.0` | 最大速度 |

---

## 3. 按键 ID 映射表

### 3.1 方向键（数字量控制）

| keyId | 名称 | 典型绑定 | 效果 |
|:-----:|------|---------|------|
| `0x01` | 前进 | `W` / ↑ | `linear_vel_x = +speed` |
| `0x02` | 后退 | `S` / ↓ | `linear_vel_x = -speed` |
| `0x03` | 左转 | `A` / ← | `angular_vel_z = +speed` |
| `0x04` | 右转 | `D` / → | `angular_vel_z = -speed` |
| `0x05` | 上升 | `U` | `linear_vel_z = +speed` |
| `0x06` | 下降 | `O` | `linear_vel_z = -speed` |
| `0x07` | 左平移 | `Q` | `linear_vel_y = +speed` |
| `0x08` | 右平移 | `E` | `linear_vel_y = -speed` |

### 3.2 摇杆（模拟量控制）

速度由 `analogValue` 决定（`32768` = 中位零点）。

| keyId | 名称 | 典型绑定 | 效果 |
|:-----:|------|---------|------|
| `0x10` | 左摇杆 X | Gamepad leftStickX | `linear_vel_y = normalized(analogValue)` |
| `0x11` | 左摇杆 Y | Gamepad leftStickY | `linear_vel_x = normalized(analogValue)` |
| `0x12` | 右摇杆 X | Gamepad rightStickX | `linear_vel_z = normalized(analogValue)` |
| `0x13` | 右摇杆 Y | Gamepad rightStickY | `target_pitch = normalized(analogValue)` |

> 归一化公式：`value = (analogValue - 32768) / 32767 × 5.0`，结果范围 `-5.0 ~ +5.0`

### 3.3 动作指令

| keyId | 名称 | 效果 |
|:-----:|------|------|
| `0x30` | 停止 | `action = "stop"` |
| `0x31` | 紧急停止 | `action = "emergency_stop"` |
| `0x32` | 起飞 | `action = "takeoff"` |
| `0x33` | 降落 | `action = "land"` |
| `0x34` | 返航 | `action = "return_home"` |
| `0x35` | 站立 | `action = "stand"`（速度归零） |
| `0x36` | 坐下 | `action = "sit"`（速度归零） |

### 3.4 系统保留

| keyId | 名称 | 说明 |
|:-----:|------|------|
| `0xFE` | 心跳 | 可选心跳帧，后端忽略 |
| `0xFF` | 保留 | 禁止使用 |

---

## 4. analogValue / speed 使用约定

| 场景 | analogValue | speed |
|------|:-----------:|:-----:|
| **方向键**（`0x01`~`0x08`） | 填 `0` | 填 `0~255` |
| **摇杆**（`0x10`~`0x13`） | 填 `0~65535` | 填 `0` |
| **动作指令**（`0x30`~`0x36`） | 填 `0` | 填 `0` |

---

## 5. 前端 JavaScript 示例

### 5.1 建立连接

```javascript
const tenantId = 'tenant001';
const deviceId = 'device123';
const token    = 'eyJhbGci...';

const ws = new WebSocket(
  `ws://127.0.0.1:8080/ce/control/${tenantId}/${deviceId}?token=${token}`
);
ws.binaryType = 'arraybuffer'; // ⚠️ 必须设置
```

### 5.2 发送控制帧

```javascript
/**
 * 构造并发送一个 6 字节 V1 控制帧
 */
function sendControl(keyId, eventType, analogValue = 0, speed = 128) {
  if (ws.readyState !== WebSocket.OPEN) return;

  const buf  = new ArrayBuffer(6);
  const view = new DataView(buf);

  view.setUint8(0, 0x01);          // version = 0x01
  view.setUint8(1, keyId);
  view.setUint8(2, eventType);     // 0=按下, 1=释放
  view.setUint16(3, analogValue);  // 大端序
  view.setUint8(5, speed);

  ws.send(buf);
}
```

### 5.3 键盘事件绑定

```javascript
const KEY_MAP = {
  'KeyW':      0x01,  // 前进
  'KeyS':      0x02,  // 后退
  'KeyA':      0x03,  // 左转
  'KeyD':      0x04,  // 右转
  'KeyU':      0x05,  // 上升
  'KeyO':      0x06,  // 下降
  'KeyQ':      0x07,  // 左平移
  'KeyE':      0x08,  // 右平移
};

let currentSpeed = 128;
const pressedSet = new Set();

document.addEventListener('keydown', (e) => {
  const keyId = KEY_MAP[e.code];
  if (keyId === undefined || pressedSet.has(e.code)) return;
  pressedSet.add(e.code);
  sendControl(keyId, 0, 0, currentSpeed);
});

document.addEventListener('keyup', (e) => {
  const keyId = KEY_MAP[e.code];
  if (keyId === undefined) return;
  pressedSet.delete(e.code);
  sendControl(keyId, 1, 0, 0);
});
```

### 5.4 动作指令按钮

```javascript
document.getElementById('btn-takeoff').addEventListener('click', () => sendControl(0x32, 0, 0, 0));
document.getElementById('btn-land').addEventListener('click', () => sendControl(0x33, 0, 0, 0));
document.getElementById('btn-return-home').addEventListener('click', () => sendControl(0x34, 0, 0, 0));
document.getElementById('btn-emergency-stop').addEventListener('click', () => sendControl(0x31, 0, 0, 0));
document.getElementById('btn-stop').addEventListener('click', () => sendControl(0x30, 0, 0, 0));
```

### 5.5 Gamepad 摇杆

```javascript
function pollGamepad() {
  const gp = navigator.getGamepads()[0];
  if (!gp) { requestAnimationFrame(pollGamepad); return; }

  const lx = Math.round((gp.axes[0] + 1) * 32767.5);
  const ly = Math.round((gp.axes[1] + 1) * 32767.5);
  sendControl(0x10, 0, lx, 0);
  sendControl(0x11, 0, ly, 0);

  const rx = Math.round((gp.axes[2] + 1) * 32767.5);
  const ry = Math.round((gp.axes[3] + 1) * 32767.5);
  sendControl(0x12, 0, rx, 0);
  sendControl(0x13, 0, ry, 0);

  requestAnimationFrame(pollGamepad);
}
requestAnimationFrame(pollGamepad);
```

---

## 6. MoveCommand 下发格式参考

后端将二进制帧解析后转换为如下 JSON，经 Redis Stream → message-engine → MQTT 下发给设备：

```json
{
  "msg_type": "move_cmd",
  "msg_version": "1.0",
  "device_id": "device123",
  "timestamp_ns": 1773762251000000,
  "controller": "websocket",
  "linear_vel_x": 2.51,
  "linear_vel_y": 0.0,
  "linear_vel_z": 0.0,
  "angular_vel_z": 0.0,
  "target_roll": 0.0,
  "target_pitch": 0.0,
  "target_yaw": 0.0,
  "action": "",
  "extra_json": ""
}
```

---

## 7. 快速对照表

```
场景               │ keyId  │ eventType │ analogValue │ speed
───────────────────┼────────┼───────────┼─────────────┼──────
前进（中速）        │ 0x01   │ 0         │ 0           │ 128
左摇杆 X 偏移       │ 0x10   │ 0         │ 45000       │ 0
起飞               │ 0x32   │ 0         │ 0           │ 0
紧急停止            │ 0x31   │ 0         │ 0           │ 0
降落               │ 0x33   │ 0         │ 0           │ 0
返航               │ 0x34   │ 0         │ 0           │ 0
心跳帧             │ 0xFE   │ 0         │ 0           │ 0
```

---

## 8. 注意事项

1. **`ws.binaryType = 'arraybuffer'`** 必须设置。
2. **字节序统一大端**，`DataView` 不传第三个参数（默认大端）。
3. **version 字段必须为 `0x01`**，后端通过首字节路由解码器。
4. **speed 字段**：方向键必须填有效值（`1~255`），否则设备不动。
5. V1 一帧只能表达一个轴，**无法多方向组合**。如需同时前进+左转，请使用 [V2 协议](websocket-binary-protocol-v2.md)。

