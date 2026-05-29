package com.ovis.cloud.equipment.mapper;

import com.ovis.cloud.equipment.model.dao.KeyMappingDAO;
import org.apache.ibatis.annotations.*;

/**
 * 键位映射 Mapper（位于 ${schema}.${table}，table 默认 control_key_mapping）。
 * <p>
 * 主维度：(device_id, protocol_version)。
 * 历史 device_id IS NULL 的行作为租户级回退保留，仅参与读路径。
 */
@Mapper
@SuppressWarnings("SqlResolve")
public interface KeyMappingMapper {

    /**
     * 兜底建表（不带唯一约束，唯一性通过部分唯一索引保证）。
     * 索引由 {@link #ensureDeviceUniqueIndex} / {@link #ensureTenantLegacyUniqueIndex} 单独创建，
     * 以便对存量表也能平滑迁移。
     */
    @Update("CREATE TABLE IF NOT EXISTS ${schema}.${table} (" +
            "id VARCHAR(64) PRIMARY KEY, " +
            "tenant_id VARCHAR(64) NOT NULL, " +
            "device_id VARCHAR(64), " +
            "protocol_version VARCHAR(16) NOT NULL, " +
            "preset_id VARCHAR(64), " +
            "mapping JSONB NOT NULL, " +
            "version BIGINT NOT NULL DEFAULT 0, " +
            "updated_by VARCHAR(64), " +
            "created_at TIMESTAMP DEFAULT NOW() NOT NULL, " +
            "updated_at TIMESTAMP DEFAULT NOW() NOT NULL" +
            ")")
    void ensureTable(@Param("schema") String schema, @Param("table") String table);

    /** 兜底为存量表新增 device_id 列（幂等） */
    @Update("ALTER TABLE ${schema}.${table} ADD COLUMN IF NOT EXISTS device_id VARCHAR(64)")
    void ensureDeviceIdColumn(@Param("schema") String schema, @Param("table") String table);

    /** 兜底移除旧的 (tenant_id, protocol_version) 唯一约束（幂等） */
    @Update("ALTER TABLE ${schema}.${table} DROP CONSTRAINT IF EXISTS uk_keymap_tenant_proto")
    void dropLegacyTenantUnique(@Param("schema") String schema, @Param("table") String table);

    /** 兜底创建设备维度唯一索引（幂等） */
    @Update("CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_device_proto " +
            "ON ${schema}.${table} (device_id, protocol_version) " +
            "WHERE device_id IS NOT NULL")
    void ensureDeviceUniqueIndex(@Param("schema") String schema, @Param("table") String table);

    /** 兜底创建租户级回退唯一索引（device_id IS NULL 时） */
    @Update("CREATE UNIQUE INDEX IF NOT EXISTS uk_keymap_tenant_proto_legacy " +
            "ON ${schema}.${table} (tenant_id, protocol_version) " +
            "WHERE device_id IS NULL")
    void ensureTenantLegacyUniqueIndex(@Param("schema") String schema, @Param("table") String table);

    // ==================== 设备维度（主路径） ====================

    @Select("SELECT id, tenant_id, device_id, protocol_version, preset_id, mapping::text AS mapping, " +
            "version, updated_by, created_at, updated_at " +
            "FROM ${schema}.${table} " +
            "WHERE device_id = #{deviceId} AND protocol_version = #{protocolVersion}")
    KeyMappingDAO getByDeviceAndProtocol(@Param("deviceId") String deviceId,
                                         @Param("protocolVersion") String protocolVersion,
                                         @Param("schema") String schema,
                                         @Param("table") String table);

    @Insert("INSERT INTO ${schema}.${table} " +
            "(id, tenant_id, device_id, protocol_version, preset_id, mapping, version, updated_by, created_at, updated_at) " +
            "VALUES (#{dao.id}, #{dao.tenantId}, #{dao.deviceId}, #{dao.protocolVersion}, #{dao.presetId}, " +
            "CAST(#{dao.mapping} AS jsonb), #{dao.version}, #{dao.updatedBy}, NOW(), NOW())")
    int insert(@Param("dao") KeyMappingDAO dao,
               @Param("schema") String schema,
               @Param("table") String table);

    /**
     * 设备维度乐观锁更新：仅当数据库当前 version 等于传入 expectedVersion 时才会成功。
     * @return 影响行数（0 表示版本冲突或行不存在）
     */
    @Update("UPDATE ${schema}.${table} SET " +
            "preset_id = #{dao.presetId}, " +
            "mapping = CAST(#{dao.mapping} AS jsonb), " +
            "version = version + 1, " +
            "updated_by = #{dao.updatedBy}, " +
            "updated_at = NOW() " +
            "WHERE device_id = #{dao.deviceId} AND protocol_version = #{dao.protocolVersion} " +
            "AND version = #{expectedVersion}")
    int updateDeviceWithVersion(@Param("dao") KeyMappingDAO dao,
                                @Param("expectedVersion") Long expectedVersion,
                                @Param("schema") String schema,
                                @Param("table") String table);

    @Delete("DELETE FROM ${schema}.${table} " +
            "WHERE device_id = #{deviceId} AND protocol_version = #{protocolVersion}")
    int deleteByDeviceAndProtocol(@Param("deviceId") String deviceId,
                                  @Param("protocolVersion") String protocolVersion,
                                  @Param("schema") String schema,
                                  @Param("table") String table);

    // ==================== 租户维度（仅读，兼容回退） ====================

    /**
     * 读取租户级回退记录（device_id IS NULL）。
     * 仅用于历史兼容：当设备未配置自定义映射时，回退到该租户的整套映射。
     */
    @Select("SELECT id, tenant_id, device_id, protocol_version, preset_id, mapping::text AS mapping, " +
            "version, updated_by, created_at, updated_at " +
            "FROM ${schema}.${table} " +
            "WHERE tenant_id = #{tenantId} AND protocol_version = #{protocolVersion} " +
            "AND device_id IS NULL")
    KeyMappingDAO getLegacyTenantFallback(@Param("tenantId") String tenantId,
                                          @Param("protocolVersion") String protocolVersion,
                                          @Param("schema") String schema,
                                          @Param("table") String table);
}

