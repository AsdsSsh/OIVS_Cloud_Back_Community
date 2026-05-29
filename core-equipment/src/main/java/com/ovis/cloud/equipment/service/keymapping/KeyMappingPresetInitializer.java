package com.ovis.cloud.equipment.service.keymapping;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 键位映射启动初始化器：
 * <ol>
 *   <li>幂等地创建 {@code sys_equipment.control_key_preset} 表</li>
 *   <li>幂等地写入 V1 / V2 两套默认预设种子（{@code default-v1} / {@code default-v2}）</li>
 * </ol>
 * 该组件不会触碰任何租户 Schema；租户键位映射表由 {@code KeyMappingServiceE.ensureSchemaTable}
 * 在首次访问时按需创建，或由 {@code TenantSchemaService} 在创建租户 Schema 时一并初始化。
 */
@Slf4j
@Component
public class KeyMappingPresetInitializer {

    private static final String CREATE_PRESET_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS sys_equipment.control_key_preset (" +
                    "id VARCHAR(64) PRIMARY KEY, " +
                    "name VARCHAR(128) NOT NULL, " +
                    "protocol_version VARCHAR(16) NOT NULL, " +
                    "description TEXT, " +
                    "mapping JSONB NOT NULL, " +
                    "is_default BOOLEAN DEFAULT FALSE NOT NULL, " +
                    "created_at TIMESTAMP DEFAULT NOW() NOT NULL, " +
                    "updated_at TIMESTAMP DEFAULT NOW() NOT NULL" +
                    ")";

    /**
     * 新结构（schemaVersion 2.0）：以「功能 → 按键」为主键。
     * <ul>
     *   <li>{@code functionMap} 的 key 是固定功能 ID（forward/backward/...），value 含 {@code key}（按键码或 ""）+ 元数据。</li>
     *   <li>未设置按键时 {@code key = ""}。</li>
     *   <li>服务端校验：所有非空 key 不可重复。</li>
     * </ul>
     */
    private static final String DEFAULT_V1_MAPPING = """
            {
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
            }
            """;

    private static final String DEFAULT_V2_MAPPING = """
            {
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
            }
            """;

    private final JdbcTemplate jdbcTemplate;

    public KeyMappingPresetInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void init() {
        try {
            jdbcTemplate.execute(CREATE_PRESET_TABLE_SQL);
            // 一次性切换为「功能 → 按键」结构：默认预设强制覆盖（schemaVersion 2.0）
            seed("default-v1", "默认键位映射 V1（6 字节单 keyId 协议）", "v1", DEFAULT_V1_MAPPING);
            seed("default-v2", "默认键位映射 V2（14 字节全轴协议）",  "v2", DEFAULT_V2_MAPPING);
            log.info("[KeyMappingPresetInitializer] 默认预设初始化完成（schemaVersion=2.0）");
        } catch (Exception e) {
            // 不阻断服务启动
            log.error("[KeyMappingPresetInitializer] 初始化失败，将在下次启动时重试: {}", e.getMessage(), e);
        }
    }

    /**
     * 强制覆盖默认预设（ON CONFLICT DO UPDATE），保证存量库切换到 schemaVersion=2.0。
     */
    private void seed(String id, String name, String protocolVersion, String mappingJson) {
        jdbcTemplate.update(
                "INSERT INTO sys_equipment.control_key_preset " +
                        "(id, name, protocol_version, description, mapping, is_default, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, CAST(? AS jsonb), TRUE, NOW(), NOW()) " +
                        "ON CONFLICT (id) DO UPDATE SET " +
                        "  name = EXCLUDED.name, " +
                        "  protocol_version = EXCLUDED.protocol_version, " +
                        "  description = EXCLUDED.description, " +
                        "  mapping = EXCLUDED.mapping, " +
                        "  is_default = TRUE, " +
                        "  updated_at = NOW()",
                id, name, protocolVersion, name, mappingJson);
    }
}

