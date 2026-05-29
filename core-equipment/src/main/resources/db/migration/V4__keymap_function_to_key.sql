-- ============================================================================
-- 控制端键位映射 - schemaVersion 2.0 一次性切换
--   旧结构：keyMap[KeyW] = {type, axis, sign, label}        （按键 -> 功能）
--   新结构：functionMap[forward] = {key, type, axis, sign, label}  （功能 -> 按键）
--
-- 服务端从此版本开始：
--   1) 写入接口仅接受新结构（functionMap），并强制按键不可重复；
--   2) 未设置按键的功能 key="";
--   3) 默认预设由 KeyMappingPresetInitializer 启动时强制覆盖（含本脚本同等内容兜底）。
--
-- 使用方式：
--   - 全局预设：直接执行本文件 part 1 即可；
--   - 各租户存量自定义映射：对每个租户 schema 执行 part 2 中的 UPDATE。
-- ============================================================================

-- ========== part 1: 刷新全局默认预设 ==========================================
INSERT INTO sys_equipment.control_key_preset (
    id, name, protocol_version, description, mapping, is_default, created_at, updated_at
) VALUES (
    'default-v1',
    '默认键位映射 V1（6 字节单 keyId 协议）',
    'v1',
    '默认键位映射 V1（6 字节单 keyId 协议）',
    CAST('{
      "schemaVersion": "2.0",
      "protocolVersion": "v1",
      "functionMap": {
        "forward":     {"key": "KeyW", "type": "axis",   "axis": "linearVelX",  "sign": 1,  "label": "前进"},
        "backward":    {"key": "KeyS", "type": "axis",   "axis": "linearVelX",  "sign": -1, "label": "后退"},
        "turnLeft":    {"key": "KeyA", "type": "axis",   "axis": "angularVelZ", "sign": 1,  "label": "左转"},
        "turnRight":   {"key": "KeyD", "type": "axis",   "axis": "angularVelZ", "sign": -1, "label": "右转"},
        "strafeLeft":  {"key": "KeyQ", "type": "axis",   "axis": "linearVelY",  "sign": 1,  "label": "左移"},
        "strafeRight": {"key": "KeyE", "type": "axis",   "axis": "linearVelY",  "sign": -1, "label": "右移"},
        "ascend":      {"key": "KeyU", "type": "axis",   "axis": "linearVelZ",  "sign": 1,  "label": "上升"},
        "descend":     {"key": "KeyO", "type": "axis",   "axis": "linearVelZ",  "sign": -1, "label": "下降"},
        "yawLeft":     {"key": "KeyJ", "type": "axis",   "axis": "targetYaw",   "sign": 1,  "label": "偏航←"},
        "yawRight":    {"key": "KeyL", "type": "axis",   "axis": "targetYaw",   "sign": -1, "label": "偏航→"},
        "pitchUp":     {"key": "KeyI", "type": "axis",   "axis": "targetPitch", "sign": 1,  "label": "俯仰+"},
        "pitchDown":   {"key": "KeyK", "type": "axis",   "axis": "targetPitch", "sign": -1, "label": "俯仰-"},
        "standUp":     {"key": "KeyZ", "type": "action", "action": 6, "label": "站立"},
        "sitDown":     {"key": "KeyC", "type": "action", "action": 7, "label": "坐下"}
      },
      "customControlButtons": [
        {"id": "stop", "name": "停止", "actionCode": 1, "icon": "ri-stop-circle-line", "type": "warning"},
        {"id": "estop", "name": "紧急停止", "actionCode": 2, "icon": "ri-alarm-warning-line", "type": "danger"},
        {"id": "takeoff", "name": "起飞", "actionCode": 3, "icon": "ri-flight-takeoff-line", "type": "success"},
        {"id": "land", "name": "降落", "actionCode": 4, "icon": "ri-flight-land-line", "type": "primary"},
        {"id": "return", "name": "返航", "actionCode": 5, "icon": "ri-home-heart-line", "type": "info"}
      ]
    }' AS jsonb),
    TRUE, NOW(), NOW()
) ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    protocol_version = EXCLUDED.protocol_version,
    description = EXCLUDED.description,
    mapping = EXCLUDED.mapping,
    is_default = TRUE,
    updated_at = NOW();

INSERT INTO sys_equipment.control_key_preset (
    id, name, protocol_version, description, mapping, is_default, created_at, updated_at
) VALUES (
    'default-v2',
    '默认键位映射 V2（14 字节全轴协议）',
    'v2',
    '默认键位映射 V2（14 字节全轴协议）',
    CAST('{
      "schemaVersion": "2.0",
      "protocolVersion": "v2",
      "functionMap": {
        "forward":     {"key": "KeyW", "type": "axis",   "axis": "linearVelX",  "sign": 1,  "label": "前进"},
        "backward":    {"key": "KeyS", "type": "axis",   "axis": "linearVelX",  "sign": -1, "label": "后退"},
        "turnLeft":    {"key": "KeyA", "type": "axis",   "axis": "angularVelZ", "sign": 1,  "label": "左转"},
        "turnRight":   {"key": "KeyD", "type": "axis",   "axis": "angularVelZ", "sign": -1, "label": "右转"},
        "strafeLeft":  {"key": "KeyQ", "type": "axis",   "axis": "linearVelY",  "sign": 1,  "label": "左移"},
        "strafeRight": {"key": "KeyE", "type": "axis",   "axis": "linearVelY",  "sign": -1, "label": "右移"},
        "ascend":      {"key": "KeyU", "type": "axis",   "axis": "linearVelZ",  "sign": 1,  "label": "上升"},
        "descend":     {"key": "KeyO", "type": "axis",   "axis": "linearVelZ",  "sign": -1, "label": "下降"},
        "yawLeft":     {"key": "KeyJ", "type": "axis",   "axis": "targetYaw",   "sign": 1,  "label": "偏航←"},
        "yawRight":    {"key": "KeyL", "type": "axis",   "axis": "targetYaw",   "sign": -1, "label": "偏航→"},
        "pitchUp":     {"key": "KeyI", "type": "axis",   "axis": "targetPitch", "sign": 1,  "label": "俯仰+"},
        "pitchDown":   {"key": "KeyK", "type": "axis",   "axis": "targetPitch", "sign": -1, "label": "俯仰-"},
        "standUp":     {"key": "KeyZ", "type": "action", "action": 6, "label": "站立"},
        "sitDown":     {"key": "KeyC", "type": "action", "action": 7, "label": "坐下"}
      },
      "customControlButtons": [
        {"id": "stop", "name": "停止", "actionCode": 1, "icon": "ri-stop-circle-line", "type": "warning"},
        {"id": "estop", "name": "紧急停止", "actionCode": 2, "icon": "ri-alarm-warning-line", "type": "danger"},
        {"id": "takeoff", "name": "起飞", "actionCode": 3, "icon": "ri-flight-takeoff-line", "type": "success"},
        {"id": "land", "name": "降落", "actionCode": 4, "icon": "ri-flight-land-line", "type": "primary"},
        {"id": "return", "name": "返航", "actionCode": 5, "icon": "ri-home-heart-line", "type": "info"}
      ]
    }' AS jsonb),
    TRUE, NOW(), NOW()
) ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    protocol_version = EXCLUDED.protocol_version,
    description = EXCLUDED.description,
    mapping = EXCLUDED.mapping,
    is_default = TRUE,
    updated_at = NOW();


-- ========== part 2: 旧结构 keyMap → 新结构 functionMap 转换函数 =================
-- 该函数仅依赖 sys_equipment schema 的可见性，可以被各租户 schema 引用。
CREATE OR REPLACE FUNCTION sys_equipment.convert_keymap_to_functionmap(old jsonb)
    RETURNS jsonb AS $$
DECLARE
    fmap        jsonb := '{}'::jsonb;
    physical    text;
    meta        jsonb;
    fn_id       text;
BEGIN
    IF old IS NULL OR (old ? 'functionMap') THEN
        -- 已经是新结构，直接返回
        RETURN old;
    END IF;

    FOR physical, meta IN SELECT * FROM jsonb_each(COALESCE(old->'keyMap', '{}'::jsonb))
    LOOP
        fn_id := NULL;
        IF meta->>'type' = 'axis' THEN
            fn_id := CASE meta->>'axis'
                WHEN 'linearVelX'  THEN CASE WHEN (meta->>'sign')::int > 0 THEN 'forward'    ELSE 'backward'    END
                WHEN 'linearVelY'  THEN CASE WHEN (meta->>'sign')::int > 0 THEN 'strafeLeft' ELSE 'strafeRight' END
                WHEN 'linearVelZ'  THEN CASE WHEN (meta->>'sign')::int > 0 THEN 'ascend'     ELSE 'descend'     END
                WHEN 'angularVelZ' THEN CASE WHEN (meta->>'sign')::int > 0 THEN 'turnLeft'   ELSE 'turnRight'   END
                WHEN 'targetYaw'   THEN CASE WHEN (meta->>'sign')::int > 0 THEN 'yawLeft'    ELSE 'yawRight'    END
                WHEN 'targetPitch' THEN CASE WHEN (meta->>'sign')::int > 0 THEN 'pitchUp'    ELSE 'pitchDown'   END
                ELSE NULL
            END;
        ELSIF meta->>'type' = 'action' THEN
            fn_id := CASE (meta->>'action')::int
                WHEN 6 THEN 'standUp'
                WHEN 7 THEN 'sitDown'
                ELSE NULL
            END;
        END IF;

        IF fn_id IS NOT NULL THEN
            fmap := fmap || jsonb_build_object(
                fn_id,
                jsonb_build_object('key', physical) || meta
            );
        END IF;
    END LOOP;

    RETURN jsonb_build_object(
        'schemaVersion',        '2.0',
        'protocolVersion',      old->>'protocolVersion',
        'functionMap',          fmap,
        'customControlButtons', COALESCE(old->'customControlButtons', '[]'::jsonb)
    );
END;
$$ LANGUAGE plpgsql IMMUTABLE;


-- ========== part 3: 各租户 schema 存量自定义映射转换 ===========================
-- 对每个租户 schema 执行（替换 tenant_xxxxxx 为目标 schema 名）：
--
--   SET search_path = tenant_xxxxxx;
--   UPDATE control_key_mapping
--      SET mapping = sys_equipment.convert_keymap_to_functionmap(mapping),
--          updated_at = NOW()
--    WHERE mapping ? 'keyMap';
--
-- 也可在 psql 中用如下脚本批量处理所有租户 schema：
-- DO $$
-- DECLARE r record;
-- BEGIN
--   FOR r IN SELECT schema_name FROM information_schema.schemata
--            WHERE schema_name LIKE 'tenant_%' LOOP
--     EXECUTE format(
--       'UPDATE %I.control_key_mapping
--           SET mapping = sys_equipment.convert_keymap_to_functionmap(mapping),
--               updated_at = NOW()
--         WHERE mapping ? ''keyMap''', r.schema_name);
--   END LOOP;
-- END $$;

