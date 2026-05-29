-- ============================================================================
-- 刷新默认键位映射预设（default-v1 / default-v2）
-- 说明：
--   1) 对新库：不存在则插入默认预设。
--   2) 对存量库：存在则覆盖为最新默认映射。
-- ============================================================================

INSERT INTO sys_equipment.control_key_preset (
    id, name, protocol_version, description, mapping, is_default, created_at, updated_at
)
VALUES (
    'default-v1',
    '默认键位映射 V1（6 字节单 keyId 协议）',
    'v1',
    '默认键位映射 V1（6 字节单 keyId 协议）',
    CAST('{
      "schemaVersion": "1.0",
      "protocolVersion": "v1",
      "keyMap": {
        "KeyW": {"type": "axis", "axis": "linearVelX", "sign": 1, "label": "前进"},
        "KeyS": {"type": "axis", "axis": "linearVelX", "sign": -1, "label": "后退"},
        "KeyA": {"type": "axis", "axis": "angularVelZ", "sign": 1, "label": "左转"},
        "KeyD": {"type": "axis", "axis": "angularVelZ", "sign": -1, "label": "右转"},
        "KeyQ": {"type": "axis", "axis": "linearVelY", "sign": 1, "label": "左移"},
        "KeyE": {"type": "axis", "axis": "linearVelY", "sign": -1, "label": "右移"},
        "KeyU": {"type": "axis", "axis": "linearVelZ", "sign": 1, "label": "上升"},
        "KeyO": {"type": "axis", "axis": "linearVelZ", "sign": -1, "label": "下降"},
        "KeyJ": {"type": "axis", "axis": "targetYaw", "sign": 1, "label": "偏航←"},
        "KeyL": {"type": "axis", "axis": "targetYaw", "sign": -1, "label": "偏航→"},
        "KeyI": {"type": "axis", "axis": "targetPitch", "sign": 1, "label": "俯仰+"},
        "KeyK": {"type": "axis", "axis": "targetPitch", "sign": -1, "label": "俯仰-"},
        "KeyZ": {"type": "action", "action": 6, "label": "站立"},
        "KeyC": {"type": "action", "action": 7, "label": "坐下"}
      },
      "customControlButtons": [
        {"id": "stop", "name": "停止", "actionCode": 1, "icon": "ri-stop-circle-line", "type": "warning"},
        {"id": "estop", "name": "紧急停止", "actionCode": 2, "icon": "ri-alarm-warning-line", "type": "danger"},
        {"id": "takeoff", "name": "起飞", "actionCode": 3, "icon": "ri-flight-takeoff-line", "type": "success"},
        {"id": "land", "name": "降落", "actionCode": 4, "icon": "ri-flight-land-line", "type": "primary"},
        {"id": "return", "name": "返航", "actionCode": 5, "icon": "ri-home-heart-line", "type": "info"}
      ]
    }' AS jsonb),
    TRUE,
    NOW(),
    NOW()
)
ON CONFLICT (id) DO UPDATE
SET name = EXCLUDED.name,
    protocol_version = EXCLUDED.protocol_version,
    description = EXCLUDED.description,
    mapping = EXCLUDED.mapping,
    is_default = TRUE,
    updated_at = NOW();

INSERT INTO sys_equipment.control_key_preset (
    id, name, protocol_version, description, mapping, is_default, created_at, updated_at
)
VALUES (
    'default-v2',
    '默认键位映射 V2（14 字节全轴协议）',
    'v2',
    '默认键位映射 V2（14 字节全轴协议）',
    CAST('{
      "schemaVersion": "1.0",
      "protocolVersion": "v2",
      "keyMap": {
        "KeyW": {"type": "axis", "axis": "linearVelX", "sign": 1, "label": "前进"},
        "KeyS": {"type": "axis", "axis": "linearVelX", "sign": -1, "label": "后退"},
        "KeyA": {"type": "axis", "axis": "angularVelZ", "sign": 1, "label": "左转"},
        "KeyD": {"type": "axis", "axis": "angularVelZ", "sign": -1, "label": "右转"},
        "KeyQ": {"type": "axis", "axis": "linearVelY", "sign": 1, "label": "左移"},
        "KeyE": {"type": "axis", "axis": "linearVelY", "sign": -1, "label": "右移"},
        "KeyU": {"type": "axis", "axis": "linearVelZ", "sign": 1, "label": "上升"},
        "KeyO": {"type": "axis", "axis": "linearVelZ", "sign": -1, "label": "下降"},
        "KeyJ": {"type": "axis", "axis": "targetYaw", "sign": 1, "label": "偏航←"},
        "KeyL": {"type": "axis", "axis": "targetYaw", "sign": -1, "label": "偏航→"},
        "KeyI": {"type": "axis", "axis": "targetPitch", "sign": 1, "label": "俯仰+"},
        "KeyK": {"type": "axis", "axis": "targetPitch", "sign": -1, "label": "俯仰-"},
        "KeyZ": {"type": "action", "action": 6, "label": "站立"},
        "KeyC": {"type": "action", "action": 7, "label": "坐下"}
      },
      "customControlButtons": [
        {"id": "stop", "name": "停止", "actionCode": 1, "icon": "ri-stop-circle-line", "type": "warning"},
        {"id": "estop", "name": "紧急停止", "actionCode": 2, "icon": "ri-alarm-warning-line", "type": "danger"},
        {"id": "takeoff", "name": "起飞", "actionCode": 3, "icon": "ri-flight-takeoff-line", "type": "success"},
        {"id": "land", "name": "降落", "actionCode": 4, "icon": "ri-flight-land-line", "type": "primary"},
        {"id": "return", "name": "返航", "actionCode": 5, "icon": "ri-home-heart-line", "type": "info"}
      ]
    }' AS jsonb),
    TRUE,
    NOW(),
    NOW()
)
ON CONFLICT (id) DO UPDATE
SET name = EXCLUDED.name,
    protocol_version = EXCLUDED.protocol_version,
    description = EXCLUDED.description,
    mapping = EXCLUDED.mapping,
    is_default = TRUE,
    updated_at = NOW();

