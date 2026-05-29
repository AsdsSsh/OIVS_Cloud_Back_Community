-- ============================================================================
-- 控制端键位映射 - 数据库迁移脚本（方案 C：PostgreSQL 权威 + Redis 缓存）
--
-- 适用场景：
--   1. 全新部署：core-equipment 启动时会通过 KeyMappingPresetInitializer
--      自动幂等创建 sys_equipment.control_key_preset 并写入 default-v1 / default-v2 种子。
--   2. 存量租户：因为旧的 TenantSchemaService 没有创建 control_key_mapping，
--      首次访问租户键位映射接口时会通过 KeyMappingMapper.ensureTable 兜底建表，
--      也可以提前在每个租户 Schema 中执行下方 #2 部分。
--   3. 新建租户：TenantSchemaService.createAndInitSchema 会自动建表。
-- ============================================================================

-- 1) 全局默认预设表（public schema） -----------------------------------------
CREATE TABLE IF NOT EXISTS sys_equipment.control_key_preset (
    id               VARCHAR(64)  PRIMARY KEY,
    name             VARCHAR(128) NOT NULL,
    protocol_version VARCHAR(16)  NOT NULL,
    description      TEXT,
    mapping          JSONB        NOT NULL,
    is_default       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_key_preset_protocol
    ON sys_equipment.control_key_preset (protocol_version, is_default);


-- 2) 设备级键位映射表（每个租户 Schema 各执行一次） ---------------------------
-- 使用方式：将下面的 tenant_xxxxxx 替换为实际 schema 名称（与 TenantSchemaService.buildSchemaName 一致）。
--   psql ... -c "SET search_path = tenant_xxxxxx; <下方 SQL>"
-- 主维度：(device_id, protocol_version)。device_id 为 NULL 表示历史租户级回退记录，
-- 仅作为读路径回退使用，新写入必须带上 device_id。
CREATE TABLE IF NOT EXISTS control_key_mapping (
    id               VARCHAR(64)  PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    device_id        VARCHAR(64),
    protocol_version VARCHAR(16)  NOT NULL,
    preset_id        VARCHAR(64),
    mapping          JSONB        NOT NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    updated_by       VARCHAR(64),
    created_at       TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- 设备维度唯一：每个设备在每个协议版本下仅一行
CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_device_proto
    ON control_key_mapping (device_id, protocol_version)
    WHERE device_id IS NOT NULL;

-- 历史租户级回退唯一：device_id IS NULL 时，每个 (tenant_id, protocol_version) 仅一行
CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_tenant_proto_legacy
    ON control_key_mapping (tenant_id, protocol_version)
    WHERE device_id IS NULL;

