# 控制端键位映射 API 文档（core-equipment）

> **更新日期**: 2026-05-04 &nbsp;|&nbsp; **方案**: PostgreSQL 权威 + Redis（DB 11）一级缓存
>
> ⚠️ **schemaVersion 2.0 不兼容变更（一次性切换）**：mapping 由「按键 → 功能」改为「**功能 → 按键**」。
> - 旧 `keyMap[KeyW] = {axis,sign,...}` 已废弃；
> - 新 `functionMap[forward] = {"key":"KeyW", "type":"axis", "axis":"linearVelX", "sign":1, "label":"前进"}`；
> - **未设置按键时 `key = ""`**；
> - 服务端在 `PUT` 时会**强制校验所有非空 `key` 不可重复**，重复则返回 `KEY_MAPPING_DUPLICATE_KEY`。
>
> ⚠️ 同时维度仍为「**设备 + 协议版本**」：所有读写接口必须传 `deviceId`，且后端会校验该设备是否存在并归属当前 `tenantId`，
> 失败返回错误码 `DEVICE_NOT_FOUND`。

## 概览

OVISCloud 控制端二进制协议（V1 / V2）原本使用 **代码内置** 的 keyId / 物理键 → 动作映射。
为支持每**台设备**独立自定义键位（同时保留全局默认预设），本接口提供：

- 默认预设：`sys_equipment.control_key_preset`，启动时由 `KeyMappingPresetInitializer` 写入 `default-v1` / `default-v2`。
- 设备覆盖：`tenant_xxx.control_key_mapping`，每台设备在每个 `protocolVersion` 仅一行，按 `(device_id, protocol_version)` 唯一。
- 租户级回退（历史兼容）：`device_id IS NULL` 的旧记录仅作为读路径回退保留，不再写入。
- 缓存：Redis DB 11，Key = `keymap:device:{tenantId}:{deviceId}:{protocolVersion}`，TTL 1 小时。

读路径：**Redis 缓存 → 设备自定义 → 租户级回退（历史） → 默认预设**；
写路径：**DB 乐观锁 UPSERT → 失效设备维度缓存**。

---

## 鉴权

所有接口走网关，要求 `X-User-Id` 头（由 gateway 注入）。后端调用 `PermissionHelper.hasPermission`：

- userId 自己的 tenantId → 放行
- 主账号查/改其子账号 tenantId → 放行
- 其他 → 业务错误 `PERMISSION_DENIED`

---

## 设备校验

`deviceId` 必填，后端会在 `tenant_xxx.equipment_instance` 中按 `id` 查询：

- 设备不存在 → 返回 `DEVICE_NOT_FOUND`
- 设备存在但 `tenant_id` 不等于请求的 `tenantId` → 返回 `DEVICE_NOT_FOUND`

---

## 协议版本

| 值 | 协议帧 | 说明 |
|----|--------|------|
| `v1` | 6 字节单 keyId | 见 [websocket-binary-protocol-v1.md](websocket-binary-protocol-v1.md) |
| `v2` | 14 字节全轴 | 见 [websocket-binary-protocol-v2.md](websocket-binary-protocol-v2.md) |

> 后端会强校验 mapping 顶层包含 `functionMap`，且各功能 entry 的 `key` 字段为字符串、非空 key 不重复。
> 其余字段（`type`/`axis`/`sign`/`action`/`label`）仅做最小必要校验，前端可按协议自行扩展。

### Mapping 结构（schemaVersion 2.0）

```jsonc
{
  "schemaVersion": "2.0",
  "protocolVersion": "v2",
  "functionMap": {
    "forward":     {"key": "KeyW", "type": "axis",   "axis": "linearVelX",  "sign": 1,  "label": "前进"},
    "backward":    {"key": "",     "type": "axis",   "axis": "linearVelX",  "sign": -1, "label": "后退"},   // 未设置
    "standUp":     {"key": "KeyZ", "type": "action", "action": 6, "label": "站立"}
  },
  "customControlButtons": [ /* 自定义触屏按钮，结构沿用旧版 */ ]
}
```

#### 功能 ID 列表（默认预设）

| 功能 ID | 中文 | 协议字段 |
|--------|------|---------|
| forward / backward | 前进 / 后退 | axis = linearVelX (±1) |
| strafeLeft / strafeRight | 左移 / 右移 | axis = linearVelY (±1) |
| ascend / descend | 上升 / 下降 | axis = linearVelZ (±1) |
| turnLeft / turnRight | 左转 / 右转 | axis = angularVelZ (±1) |
| yawLeft / yawRight | 偏航← / 偏航→ | axis = targetYaw (±1) |
| pitchUp / pitchDown | 俯仰+ / 俯仰- | axis = targetPitch (±1) |
| standUp | 站立 | action = 6 |
| sitDown | 坐下 | action = 7 |

---

## `source` 取值

| 值 | 含义 | 前端建议展示 |
|------|------|--------------|
| `device` | 命中设备自定义映射 | 「设备自定义」 |
| `tenant` | 命中租户级历史兼容记录（device_id IS NULL） | 「租户默认（历史）」 |
| `preset` | 回退到平台默认预设 | 「平台预设」 |

> 命中 `tenant`/`preset` 时，响应中的 `deviceId` 会回显请求的 `deviceId`，便于前端按设备展示。

---

## 接口

所有响应包裹在统一 `Result<T>`：`{ "state": 200, "description": "success", "receive": ... }`。

### 1. GET `/equipment/key-mapping/effective`

返回当前生效的键位映射（缓存 → 设备 → 租户回退 → 预设）。

**Query**

| 参数 | 必填 | 默认 | 说明 |
|------|:----:|:----:|------|
| tenantId | ✅ | — | 租户 ID（主账号或子账号） |
| deviceId | ✅ | — | 设备 ID，必须属于该 tenantId |
| protocolVersion | — | v2 | `v1` / `v2` |

**响应 receive**

```json
{
  "tenantId": "tenant001",
  "deviceId": "device123",
  "protocolVersion": "v2",
  "presetId": "default-v2",
  "source": "preset",
  "mapping": { /* 完整映射 */ },
  "version": 0,
  "updatedBy": null,
  "createdAt": null,
  "updatedAt": null
}
```

### 2. PUT `/equipment/key-mapping`

整包替换设备键位映射；首次写入 `version` 传 0。

**请求体**

```json
{
  "tenantId": "tenant001",
  "deviceId": "device123",
  "protocolVersion": "v2",
  "presetId": "default-v2",
  "mapping": { /* 完整映射对象 */ },
  "version": 0
}
```

**响应**：返回写入后的 `KeyMappingVO`，`version` 自增 1，`source = "device"`。

**错误码**

| state | 触发条件 |
|------:|----------|
| 400 + KEY_MAPPING_INVALID | 参数缺失（含 deviceId 缺失）或 protocolVersion 不在 [v1, v2] |
| 400 + KEY_MAPPING_FUNCTION_MAP_REQUIRED | mapping 缺少 `functionMap` 或结构非法 |
| 400 + KEY_MAPPING_DUPLICATE_KEY | 同一按键被绑定到多个功能（未设置 `key=""` 不参与去重） |
| 400 + KEY_MAPPING_VERSION_CONFLICT | 传入 version 与服务端不一致（被他人覆盖） |
| 400 + PERMISSION_DENIED | 当前用户无权操作该 tenantId |
| 400 + TENANT_SCHEMA_NOT_FOUND | 租户未付费或未创建 Schema |
| 400 + DEVICE_NOT_FOUND | 设备不存在或不属于该 tenantId |

### 3. POST `/equipment/key-mapping/reset`

删除设备自定义映射，使其回退到租户级映射或默认预设。

**Query**：`tenantId`（必填）、`deviceId`（必填）、`protocolVersion`（默认 v2）。

### 4. GET `/equipment/key-mapping/presets`

列出全局默认预设（`is_default = true` 优先）。

**Query**：`protocolVersion`（可选，过滤）。

---

## 缓存与并发

- 缓存 Key：`keymap:device:{tenantId}:{deviceId}:{protocolVersion}`，TTL 1 小时。
- 写后失效缓存：保证下次读直接回源 DB。
- 并发写入：基于 `version` 列做乐观锁；冲突时返回 `KEY_MAPPING_VERSION_CONFLICT`，由前端重读后再提交。
- 默认预设变更：当前不会触发设备自动跟随；如需迁移，请在数据库直接更新 `sys_equipment.control_key_preset` 后让设备主动 `reset` 或重新 `PUT`。

## 部署注意

- 全新部署：启动 core-equipment 即自动建表 + 写入种子（schemaVersion 2.0）。
- 存量租户（一次性切换至 schemaVersion 2.0）：
  - 启动后 `KeyMappingPresetInitializer` 会强制覆盖 `default-v1` / `default-v2` 为新结构。
  - 旧的 `keyMap` 自定义行需执行 `core-equipment/src/main/resources/db/migration/V4__keymap_function_to_key.sql`：
    - part 1：刷新全局预设（幂等）；
    - part 2：注册 `sys_equipment.convert_keymap_to_functionmap(jsonb)` 转换函数；
    - part 3：在每个租户 schema 上 `UPDATE control_key_mapping SET mapping = sys_equipment.convert_keymap_to_functionmap(mapping)` 即可。
  - 历史 `device_id IS NULL` 的租户级回退行同样会被转换；旧的 V3 兼容索引继续生效。

## 数据库结构（每租户 Schema）

```sql
CREATE TABLE control_key_mapping (
    id               VARCHAR(64) PRIMARY KEY,
    tenant_id        VARCHAR(64) NOT NULL,
    device_id        VARCHAR(64),                   -- NULL = 历史租户级回退
    protocol_version VARCHAR(16) NOT NULL,
    preset_id        VARCHAR(64),
    mapping          JSONB        NOT NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    updated_by       VARCHAR(64),
    created_at       TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- 设备维度唯一（device_id 非空才参与唯一性）
CREATE UNIQUE INDEX uk_keymap_device_proto
    ON control_key_mapping (device_id, protocol_version)
    WHERE device_id IS NOT NULL;

-- 历史租户级回退唯一
CREATE UNIQUE INDEX uk_keymap_tenant_proto_legacy
    ON control_key_mapping (tenant_id, protocol_version)
    WHERE device_id IS NULL;
```

---

# 终端键位映射 API 文档（handheld-terminal）

> **更新日期**: 2026-04-30 &nbsp;|&nbsp; **方案**: PostgreSQL（`sys_equipment.terminal_key_mapping`）+ Redis（DB 14）一级缓存
>
> 终端键位映射描述「**手持终端物理按键 → 应用/控制动作**」（含 app 内导航 + 控制指令），
> 与 core-equipment 的「设备协议级 keyId 映射」是**独立概念**：终端未自定义时回退到平台
> 内置的 **手持终端默认预设**，**不**回退到设备/租户/协议预设。

## 概览

- 维度（唯一键）：`(terminal_id, device_id, protocol_version)`（Option B —— 同一终端控制不同设备可有不同布局）。
- 表：`sys_equipment.terminal_key_mapping`（共享 schema，行内 `tenant_id` 用于隔离 + 一致性校验）。
- 缓存：Redis DB 14，Key = `keymap:terminal:{tenantId}:{terminalId}:{deviceId}:{protocolVersion}`，TTL 1 小时。
- **读路径**：Redis 缓存 → 终端级（本表）→ 手持终端默认预设 `handheld-default-v1`。
- **写路径**：终端级表的 DB 乐观锁 UPSERT → 失效终端维度缓存。

## 一致性 / 错误码

写读时强制：`terminal.tenant_id == request.tenantId`。任何不匹配 **统一对外返回** `40006 PERMISSION_DENIED`，
服务端日志按下列原因细分：

| 内部 denyReason       | 触发条件                                |
|-----------------------|-----------------------------------------|
| `terminal_not_found`  | `terminal_id` 在 `handheld_terminal` 不存在 |
| `terminal_mismatch`   | 终端的 tenantId 与请求 tenantId 不一致 |

## 响应字段

| 字段           | 取值                                      | 含义 |
|----------------|-------------------------------------------|------|
| `source`       | `terminal` / `preset`                     | 数据来源 |
| `mappingScope` | `terminal_device` / `preset`              | 命中范围 |

> **前端可忽略的字段：`presetId`**
>
> - 含义：派生自的预设 ID。
> - 当前阶段：平台只有一套默认预设 `handheld-default-v1`，**前端不需要读、不需要传**。
>   - 读：响应里的 `presetId` 始终是 `handheld-default-v1`，按它判断没有任何信息量。
>   - 写：`PUT` 请求体可以**不传** `presetId`，后端会自动填默认值。
> - 保留原因：将来若按设备类型提供多套内置预设（无人机 / 机器狗 / 工程车），用此字段做溯源标识。
> - 简单结论：**当前版本完全忽略这个字段即可**。

## 默认预设

预设 ID：`handheld-default-v1`。

物理按键（21 个，按硬件布局）：
```
bottomright3, bottomright2, bottomright1, middleright2, right, enter, left,
topleft1, topright1, down, middleright1, up, middleleft1, middleleft2,
bottomleft3, bottomleft2, bottomleft1, middletop1, middletop2, topright2, middleleft3
```
默认全部映射到 `NONE`（无动作），由前端按键设置页二次配置。

可选动作分类：`system` / `control` / `app`。详见 `GET /terminal/key-mapping/actions`。

## 接口

base path：`/terminal/key-mapping`（在终端注册响应 `keyMappingApi` 中下发）。

| 方法 | 路径 | 说明 |
|------|------|------|
| GET  | `/effective` | 取生效映射（`tenantId`/`terminalId`/`deviceId` 必填，`protocolVersion` 默认 v2） |
| PUT  | ``           | 整包更新（乐观锁，`version` 必填，首写传 0） |
| POST | `/reset`     | 删除终端级映射，回退默认预设 |
| GET  | `/preset`    | 默认预设（按键 + 默认动作） |
| GET  | `/actions`   | 可选动作清单（`id` / `label` / `category`） |
| GET  | `/buttons`   | 物理按键 ID 列表（按硬件布局顺序） |

`GET /effective` 命中终端级响应示例：

```json
{
  "code": 200,
  "message": "success",
  "data": {
    "tenantId": "T01",
    "terminalId": "HANDHELD_ABCD1234",
    "deviceId": "D-001",
    "protocolVersion": "v2",
    "mappingScope": "terminal_device",
    "source": "terminal",
    "presetId": "handheld-default-v1",
    "mapping": { "enter": "APP_ACTIVATE_FOCUS", "up": "APP_FOCUS_UP", "...": "..." },
    "version": 3,
    "updatedBy": "U01",
    "createdAt": "2026-04-30 12:00:00",
    "updatedAt": "2026-04-30 12:34:56"
  }
}
```

回退默认预设：`mappingScope=preset`，`source=preset`，`version=0`，`mapping` 全部 `NONE`。

`PUT` 请求体：

```json
{
  "tenantId": "T01",
  "terminalId": "HANDHELD_ABCD1234",
  "deviceId": "D-001",
  "protocolVersion": "v2",
  "mapping": { "up": "APP_FOCUS_UP", "down": "APP_FOCUS_DOWN", "enter": "APP_ACTIVATE_FOCUS" },
  "version": 0
}
```

> 字段说明：`presetId` 已省略——前端无需关心，后端会自动填默认预设。

## DDL

```sql
CREATE TABLE IF NOT EXISTS sys_equipment.terminal_key_mapping (
    id               BIGSERIAL PRIMARY KEY,
    tenant_id        VARCHAR(64) NOT NULL,
    terminal_id      VARCHAR(64) NOT NULL,
    device_id        VARCHAR(64) NOT NULL,
    protocol_version VARCHAR(16) NOT NULL,
    preset_id        VARCHAR(64),
    mapping_json     TEXT        NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    updated_by       VARCHAR(64),
    created_at       TIMESTAMP   NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_terminal_key_mapping_tid_did_pv UNIQUE (terminal_id, device_id, protocol_version)
);
```

## 注册下发

`POST /terminal/register` 响应中新增：

```json
"keyMappingApi": {
  "effectiveApi": "http://host/terminal/key-mapping/effective",
  "upsertApi":    "http://host/terminal/key-mapping",
  "resetApi":     "http://host/terminal/key-mapping/reset",
  "presetApi":    "http://host/terminal/key-mapping/preset",
  "actionsApi":   "http://host/terminal/key-mapping/actions",
  "buttonsApi":   "http://host/terminal/key-mapping/buttons"
}
```
