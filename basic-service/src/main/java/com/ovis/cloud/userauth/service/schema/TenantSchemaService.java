package com.ovis.cloud.userauth.service.schema;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 租户 Schema 管理服务
 * 为新注册的主账号租户在 PostgreSQL 中创建独立 Schema，并初始化基础业务表
 * 子账号不再创建新的Schema, 而是在表中根据 tenant_id 字段区分数据归属 这样也便于主账号对于子账号信息的查询与控制
 * 同一子账号下 设备名称不可重复，不同子账号下的设备名称可以重复 设备模板同理
 */
@Service
public class TenantSchemaService {

    private final JdbcTemplate jdbcTemplate;

    public TenantSchemaService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 根据 tenantId 生成合法的 schema 名称：tenant_{safeId}
     * <p>只保留字母、数字、下划线，防止 SQL 注入</p>
     */
    public static String buildSchemaName(String tenantId) {
        String safe = tenantId.replaceAll("[^a-zA-Z0-9_]", "_");
        return "tenant_" + safe;
    }

    /**
     * 检查 Schema 是否已存在
     */
    public boolean schemaExists(String schemaName) {
        String sql = "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, schemaName);
        return count > 0;
    }

    /**
     * 为租户(主账号)创建独立 Schema 并初始化基础业务表
     *
     * @param schemaName 已经过 {@link #buildSchemaName} 安全处理的名称
     */
    @Transactional(rollbackFor = Exception.class)
    public void createAndInitSchema(String schemaName) {
        validateSchemaName(schemaName);

        // 创建 Schema
        exec("CREATE SCHEMA IF NOT EXISTS " + quoted(schemaName));

        // 切换 search_path，后续建表语句直接使用表名
        exec("SET search_path = " + quoted(schemaName));

        // 装备模板表（先建，equipment_instance 有外键依赖它）
        exec(buildCreateEquipmentTemplate());

        // 装备实例表
        exec(buildCreateEquipmentInstance());

        // 指令记录表
        exec(buildCreateCommandLog());

        // 数据采集记录表
        exec(buildCreateDataRecord());

        // 子账号表
        exec(buildCreateSubAccount());

        // 键位映射表（设备级；保留 device_id IS NULL 行作为租户级回退）
        exec(buildCreateControlKeyMapping());
        exec(buildCreateControlKeyMappingDeviceIdx());
        exec(buildCreateControlKeyMappingTenantLegacyIdx());


        // 恢复 search_path
        exec("SET search_path = " + quoted("public"));
    }


    private static String buildCreateEquipmentTemplate() {
        return "CREATE TABLE IF NOT EXISTS equipment_template ("
                + "id          VARCHAR(64)  PRIMARY KEY, "
                + "name        VARCHAR(128) NOT NULL, "
                + "type        VARCHAR(64)  NOT NULL, "
                + "description TEXT, "
                + "protocol    " + jsonbType() + ", "
                + "data_model  " + jsonbType() + ", "
                + "tenant_id   VARCHAR(64)  NOT NULL, "
                + "created_at  TIMESTAMP    DEFAULT NOW() NOT NULL, "
                + "updated_at  TIMESTAMP    DEFAULT NOW() NOT NULL, "
                + "image       VARCHAR(512) DEFAULT '', "
                + "CONSTRAINT uk_template_name_tenant UNIQUE (name, tenant_id)"
                + ")";
    }

    private static String buildCreateEquipmentInstance() {
        return "CREATE TABLE IF NOT EXISTS equipment_instance ("
                + "id               VARCHAR(64)  PRIMARY KEY, "
                + "template_id      VARCHAR(64), "
                + "name             VARCHAR(128) NOT NULL, "
                + "status           VARCHAR(20)  DEFAULT 'OFFLINE' NOT NULL, "
                + "current_data     " + jsonbType() + ", "
                + "tenant_id        VARCHAR(64)  NOT NULL, "
                + "last_online_time TIMESTAMP, "
                + "created_at       TIMESTAMP    DEFAULT NOW() NOT NULL, "
                + "updated_at       TIMESTAMP    DEFAULT NOW() NOT NULL, "
                + "type             VARCHAR(100), "
                + "description      TEXT, "
                + "protocol         " + jsonbType() + " DEFAULT '[]'::" + jsonbType() + ", "
                + "image            VARCHAR(512) DEFAULT '', "
                + "data_model       " + jsonbType() + " DEFAULT '{}'::" + jsonbType() + ", "
                + "location         " + jsonbType() + ", "
                + "tags             " + jsonbType() + " DEFAULT '[]'::" + jsonbType() + ", "
                + "CONSTRAINT fk_instance_template FOREIGN KEY (template_id) REFERENCES equipment_template(id) ON DELETE CASCADE"
                + ")";
    }

    private static String buildCreateCommandLog() {
        return "CREATE TABLE IF NOT EXISTS command_log ("
                + "id         VARCHAR(64) PRIMARY KEY, "
                + "tenant_id  VARCHAR(64) NOT NULL, "
                + "device_id  VARCHAR(64) NOT NULL, "
                + "command    TEXT        NOT NULL, "
                + "response   TEXT, "
                + "status     VARCHAR(32) DEFAULT 'PENDING', "
                + "created_at TIMESTAMP   DEFAULT CURRENT_TIMESTAMP"
                + ")";
    }

    private static String buildCreateDataRecord() {
        return "CREATE TABLE IF NOT EXISTS data_record ("
                + "id           VARCHAR(64) PRIMARY KEY, "
                + "tenant_id    VARCHAR(64) NOT NULL, "
                + "device_id    VARCHAR(64) NOT NULL, "
                + "payload      " + jsonbType() + ", "
                + "collected_at TIMESTAMP   DEFAULT CURRENT_TIMESTAMP"
                + ")";
    }

    private static String buildCreateSubAccount() {
        return "CREATE TABLE IF NOT EXISTS sub_account ("
                + "id         VARCHAR(64) PRIMARY KEY, "
                + "name       VARCHAR(32), "
                + "created_at TIMESTAMP   DEFAULT CURRENT_TIMESTAMP"
                + ")";
    }

    /**
     * 控制端键位映射表（每租户独立）。
     * 由 core-equipment 读写，权威配置存于 PostgreSQL，Redis 做一级缓存。
     * 主维度：(device_id, protocol_version)。device_id 为 NULL 表示历史租户级回退记录，
     * 仅作为读路径回退使用，新写入必须带上 device_id。
     */
    private static String buildCreateControlKeyMapping() {
        return "CREATE TABLE IF NOT EXISTS control_key_mapping ("
                + "id               VARCHAR(64) PRIMARY KEY, "
                + "tenant_id        VARCHAR(64) NOT NULL, "
                + "device_id        VARCHAR(64), "
                + "protocol_version VARCHAR(16) NOT NULL, "
                + "preset_id        VARCHAR(64), "
                + "mapping          " + jsonbType() + " NOT NULL, "
                + "version          BIGINT      NOT NULL DEFAULT 0, "
                + "updated_by       VARCHAR(64), "
                + "created_at       TIMESTAMP   DEFAULT NOW() NOT NULL, "
                + "updated_at       TIMESTAMP   DEFAULT NOW() NOT NULL"
                + ")";
    }

    /** 设备维度唯一索引（device_id 非空才参与唯一性） */
    private static String buildCreateControlKeyMappingDeviceIdx() {
        return "CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_device_proto "
                + "ON control_key_mapping (device_id, protocol_version) "
                + "WHERE device_id IS NOT NULL";
    }

    /** 历史租户级回退唯一索引（device_id IS NULL 时仅一行） */
    private static String buildCreateControlKeyMappingTenantLegacyIdx() {
        return "CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_tenant_proto_legacy "
                + "ON control_key_mapping (tenant_id, protocol_version) "
                + "WHERE device_id IS NULL";
    }


    // 这样写是为了防止SQL方言兼容报错
    private static String jsonbType() {
        return "JSONB";
    }

    //给标识符加双引号
    private static String quoted(String identifier) {
        return "\"" + identifier + "\"";
    }


    private void exec(String sql) {
        jdbcTemplate.execute(sql);
    }

    /** 校验 schema 名称是否合法（只允许字母、数字、下划线） */
    private static void validateSchemaName(String schemaName) {
        if (schemaName == null || !schemaName.matches("^[a-zA-Z0-9_]+$")) {
            throw new IllegalArgumentException("非法的 schema 名称: " + schemaName);
        }
    }
}
