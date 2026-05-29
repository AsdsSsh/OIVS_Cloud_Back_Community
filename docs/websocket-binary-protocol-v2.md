# 设备控制 WebSocket 二进制协议 V2— 前端接入文档

> **协议版本**: V2（version=`0x03`）&nbsp;|&nbsp; **帧大小**: 14 字节 &nbsp;|&nbsp; **更新日期**: 2026-03-26
>
>
> 旧版 V1 协议见 [websocket-binary-protocol-v1.md](websocket-binary-protocol-v1.md)

---

## 1. 连接信息

| 项目 | 值 |
|------|-----|
| **协议** | WebSocket（`ws://` / `wss://`） |
| **端点** | `/ce/control/{tenantId}/{deviceId}?token=jwt` |
| **示例地址** | `ws://127.0.0.1:8080/ce/control/tenant001/device123?token=eyJhbGci...` |
| **服务端口** | `8080`（core-equipment 服务） |
| **鉴权方式** | query 参数 `token` 携带 JWT |
| **传输类型** | **二进制帧**（`ArrayBuffer`） |
| **字节序** | **大端（Big-Endian）** — 与 JavaScript `DataView` 默认一致 |

### 1.1 URL 参数说明

| 参数 | 位置 | 必填 | 说明 |
|------|------|:----:|------|
| `tenantId` | path | ✅ | 租户 ID |
| `deviceId` | path | ✅ | 设备 ID |
| `token` | query | ✅ | JWT Token（登录接口返回） |

### 1.2 鉴权说明

> - 握手时服务端校验 `token` 的签名和有效期
> - 校验失败 → HTTP 403，不会建立 WebSocket 连接
> - 校验通过 → `userId` 绑定到 session

---

## 2. 帧格式

固定 **14 字节**，大端字节序：

| 偏移 | 字段 | 类型 | 长度 | 范围 | 说明 |
|:----:|------|------|:----:|------|------|
| 0 | `version` | uint8 | 1 | 固定 `0x03` | 协议版本 |
| 1 | `action` | uint8 | 1 | `0x00~0xFF` | 动作指令编码，`0x00` = 无动作 |
| 2-3 | `linearVelX` | **int16** | 2 | `-32767 ~ +32767` | 前后速度（正=前进，负=后退） |
| 4-5 | `linearVelY` | **int16** | 2 | 同上 | 横移速度（正=左移，负=右移） |
| 6-7 | `linearVelZ` | **int16** | 2 | 同上 | 升降速度（正=上升，负=下降） |
| 8-9 | `angularVelZ` | **int16** | 2 | 同上 | 转向角速度（正=左转，负=右转） |
| 10-11 | `targetPitch` | **int16** | 2 | 同上 | 俯仰目标角 |
| 12-13 | `targetYaw` | **int16** | 2 | 同上 | 偏航目标角 |

### 2.1 速度映射
| rawInt16 | 实际值 | 说明 |
|:--------:|:------:|------|
| `0` | `0.0` | 停止 |
| `+6553` | `≈1.0` | 低速 |
| `+16383` | `≈2.5` | 中速 |
| `+32767` | `5.0` | 最大速度 |
| `-32767` | `-5.0` | 反向最大 |


---

## 3. action 编码表

| 编码 | 名称 | 说明 |
|:----:|------|------|
| `0x00` | 无动作 | 纯速度 / 姿态控制 |
| `0x01` | `stop` | 停止运动 |
| `0x02` | `emergency_stop` | 紧急停止 |
| `0x03` | `takeoff` | 起飞 |
| `0x04` | `land` | 降落 |
| `0x05` | `return_home` | 返航 |
| `0x06` | `stand` | 站立 |
| `0x07` | `sit` | 坐下 |

> `action` 和速度轴可以**同时生效**。纯速度控制时 `action` 填 `0x00`。

---

## 4. 前端 JavaScript 示例

### 4.1 建立连接

```javascript
const tenantId = 'tenant001';
const deviceId = 'device123';
const token    = 'eyJhbGci...';

const ws = new WebSocket(
  `ws://127.0.0.1:8080/ce/control/${tenantId}/${deviceId}?token=${token}`
);
ws.binaryType = 'arraybuffer'; // ⚠️ 必须设置
```

### 4.2 发送 V2 帧

```javascript
/**
 * 构造并发送一个 14 字节 V2 全轴控制帧
 * @param {number} action       动作指令 (0x00=无, 0x01=stop, ...)
 * @param {number} linearVelX   前后 int16 (-32767 ~ +32767)
 * @param {number} linearVelY   横移 int16
 * @param {number} linearVelZ   升降 int16
 * @param {number} angularVelZ  转向 int16
 * @param {number} targetPitch  俯仰 int16
 * @param {number} targetYaw    偏航 int16
 */
function sendControlV2(action, linearVelX, linearVelY, linearVelZ,
                       angularVelZ, targetPitch, targetYaw) {
  if (ws.readyState !== WebSocket.OPEN) return;

  const buf  = new ArrayBuffer(14);
  const view = new DataView(buf);

  view.setUint8(0, 0x03);                // version = 0x03
  view.setUint8(1, action);              // action
  view.setInt16(2, linearVelX);          // 前后（大端）
  view.setInt16(4, linearVelY);          // 横移
  view.setInt16(6, linearVelZ);          // 升降
  view.setInt16(8, angularVelZ);         // 转向
  view.setInt16(10, targetPitch);        // 俯仰
  view.setInt16(12, targetYaw);          // 偏航

  ws.send(buf);
}
```

### 4.3 键盘多方向合成

```javascript
const pressedKeys = new Set();
let currentSpeed = 16383; // ≈2.5 归一化

const AXIS_MAP = {
  'KeyW':      { axis: 'x',  sign: +1 },  // 前进
  'KeyS':      { axis: 'x',  sign: -1 },  // 后退
  'KeyA':      { axis: 'az', sign: +1 },  // 左转
  'KeyD':      { axis: 'az', sign: -1 },  // 右转
  'KeyU':      { axis: 'z',  sign: +1 },  // 上升
  'KeyO':      { axis: 'z',  sign: -1 },  // 下降
  'KeyQ':      { axis: 'y',  sign: +1 },  // 左平移
  'KeyE':      { axis: 'y',  sign: -1 },  // 右平移
  'KeyJ':      { axis: 'yaw',   sign: +1 },  // 偏航+
  'KeyL':      { axis: 'yaw',   sign: -1 },  // 偏航-
  'KeyI':      { axis: 'pitch', sign: +1 },  // 俯仰+
  'KeyK':      { axis: 'pitch', sign: -1 },  // 俯仰-
};

const ACTION_MAP = {
  'KeyZ': 0x06, // 站立
  'KeyC': 0x07, // 坐下
};

document.addEventListener('keydown', (e) => { pressedKeys.add(e.code); });
document.addEventListener('keyup',   (e) => { pressedKeys.delete(e.code); });
document.addEventListener('keydown', (e) => {
  const action = ACTION_MAP[e.code];
  if (action !== undefined) sendControlV2(action, 0, 0, 0, 0, 0, 0);
});

// 定时合成并发送（50ms = 20Hz）
setInterval(() => {
  let x = 0, y = 0, z = 0, az = 0, pitch = 0, yaw = 0;

  for (const code of pressedKeys) {
    const m = AXIS_MAP[code];
    if (!m) continue;
    switch (m.axis) {
      case 'x':  x  = m.sign * currentSpeed; break;
      case 'y':  y  = m.sign * currentSpeed; break;
      case 'z':  z  = m.sign * currentSpeed; break;
      case 'az': az = m.sign * currentSpeed; break;
      case 'pitch': pitch = m.sign * currentSpeed; break;
      case 'yaw': yaw = m.sign * currentSpeed; break;
    }
  }

  // 同时按 W + A → x > 0 且 az > 0 → 前进 + 左转
  sendControlV2(0x00, x, y, z, az, pitch, yaw);
}, 50);
```

### 4.4 Gamepad 摇杆 + 键盘混合

```javascript
setInterval(() => {
  const gp = navigator.getGamepads()[0];

  // 左摇杆 → 前后 + 横移
  let x   = gp ? Math.round(gp.axes[1] * -32767) : 0; // Y 轴反转
  let y   = gp ? Math.round(gp.axes[0] *  32767) : 0;
  // 右摇杆 → 升降 + 偏航
  let z   = gp ? Math.round(gp.axes[3] * -32767) : 0;
  let yaw = gp ? Math.round(gp.axes[2] *  32767) : 0;

  // 叠加键盘
  for (const code of pressedKeys) {
    const m = AXIS_MAP[code];
    if (!m) continue;
    switch (m.axis) {
      case 'x':  x   += m.sign * currentSpeed; break;
      case 'y':  y   += m.sign * currentSpeed; break;
      case 'z':  z   += m.sign * currentSpeed; break;
      case 'az': yaw += m.sign * currentSpeed; break;
    }
  }

  const clamp = v => Math.max(-32767, Math.min(32767, v));
  sendControlV2(0x00, clamp(x), clamp(y), clamp(z), 0, 0, clamp(yaw));
}, 50);
```

### 4.5 动作指令按钮

```javascript
document.getElementById('btn-takeoff').addEventListener('click', () => sendControlV2(0x03, 0, 0, 0, 0, 0, 0));
document.getElementById('btn-land').addEventListener('click', () => sendControlV2(0x04, 0, 0, 0, 0, 0, 0));
document.getElementById('btn-return-home').addEventListener('click', () => sendControlV2(0x05, 0, 0, 0, 0, 0, 0));
document.getElementById('btn-emergency-stop').addEventListener('click', () => sendControlV2(0x02, 0, 0, 0, 0, 0, 0));
document.getElementById('btn-stop').addEventListener('click', () => sendControlV2(0x01, 0, 0, 0, 0, 0, 0));
document.getElementById('btn-stand').addEventListener('click', () => sendControlV2(0x06, 0, 0, 0, 0, 0, 0));
document.getElementById('btn-sit').addEventListener('click', () => sendControlV2(0x07, 0, 0, 0, 0, 0, 0));
```

### 4.6 速度档位调节

```javascript
// HTML: <input type="range" id="speedSlider" min="0" max="32767" value="16383">
//       <span id="speedLabel">2.50</span>

const slider = document.getElementById('speedSlider');
const label  = document.getElementById('speedLabel');

slider.addEventListener('input', (e) => {
  currentSpeed = parseInt(e.target.value, 10);
  label.textContent = (currentSpeed / 32767 * 5).toFixed(2);
});
```

### 4.7 连接状态管理 & 自动重连

```javascript
let reconnectTimer = null;

ws.addEventListener('open', () => {
  console.log('[WS] 连接成功');
  if (reconnectTimer) { clearTimeout(reconnectTimer); reconnectTimer = null; }
});

ws.addEventListener('close', (e) => {
  console.warn(`[WS] 连接关闭，code=${e.code}, reason=${e.reason}`);
  pressedKeys.clear();
  reconnectTimer = setTimeout(() => {
    console.log('[WS] 尝试重连...');
    // 重新创建 WebSocket 实例
  }, 3000);
});

ws.addEventListener('error', (e) => {
  console.error('[WS] 连接错误', e);
});
```

---

## 5. MoveCommand 下发格式参考

后端将 V2 帧直接透传为如下 JSON，经 Redis Stream → message-engine → MQTT 下发给设备：

```json
{
  "msg_type": "move_cmd",
  "msg_version": "1.0",
  "device_id": "device123",
  "timestamp_ns": 1773762251000000,
  "controller": "websocket",
  "linear_vel_x": 2.50,
  "linear_vel_y": 0.0,
  "linear_vel_z": 0.0,
  "angular_vel_z": 2.50,
  "target_roll": 0.0,
  "target_pitch": 0.0,
  "target_yaw": 0.0,
  "action": "",
  "extra_json": ""
}
```

> 以上示例表示"前进 + 左转"同时生效。

---

## 8. 注意事项

1. **`ws.binaryType = 'arraybuffer'`** 必须设置。
2. **字节序统一大端**，`DataView` 的 `setInt16` 不传第三个参数（默认大端）。
3. **version 字段必须为 `0x03`**，后端通过首字节路由解码器。
4. **有帧即控制，无帧即停止**：前端在每个发送周期（建议 20~50Hz）发送当前合成状态；停止发送则设备停止。
5. **int16 范围** `-32767 ~ +32767`。
6. **action 与速度可同时生效**，纯速度控制时 action 填 `0x00`。
7. V1（version=0x01）和 V2（version=0x03）可以在同一个 WebSocket 连接中混用，后端通过首字节自动路由, 但是还是建议不要混用。

