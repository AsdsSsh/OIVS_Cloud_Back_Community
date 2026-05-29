-- ============================================================================
-- 控制端键位映射 - 主维度切换为设备（device_id, protocol_version）
--
-- 兼容策略（方案 C：不迁移历史数据）：
--   1) 增加 device_id 列（NULLABLE），保留旧的租户级行作为读路径回退；
--   2) 新增 (device_id, protocol_version) 唯一索引（仅 device_id 非空时生效）；
--   3) 旧的 (tenant_id, protocol_version) 唯一约束改为「device_id IS NULL」时生效，
--      即仅约束历史租户级回退行，避免新写入设备行触发冲突；
--   4) 该脚本需要在每个租户 Schema 执行一次：
--      psql ... -c "SET search_path = tenant_xxxxxx; <下方 SQL>"
-- ============================================================================

-- 1) 列已存在时跳过；存量库需要新增 device_id 列
ALTER TABLE control_key_mapping
    ADD COLUMN IF NOT EXISTS device_id VARCHAR(64);

-- 2) 移除旧的 (tenant_id, protocol_version) 唯一约束（如存在）
ALTER TABLE control_key_mapping
    DROP CONSTRAINT IF EXISTS uk_keymap_tenant_proto;

-- 3) 设备维度唯一索引：每个设备在每个协议版本下仅一行
CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_device_proto
    ON control_key_mapping (device_id, protocol_version)
    WHERE device_id IS NOT NULL;

-- 4) 历史租户级回退唯一索引：device_id IS NULL 时每个 (tenant_id, protocol_version) 仅一行
CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_tenant_proto_legacy
    ON control_key_mapping (tenant_id, protocol_version)
    WHERE device_id IS NULL;

