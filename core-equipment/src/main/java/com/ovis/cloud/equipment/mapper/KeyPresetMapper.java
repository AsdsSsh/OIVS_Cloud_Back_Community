package com.ovis.cloud.equipment.mapper;

import com.ovis.cloud.equipment.model.dao.KeyPresetDAO;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 全局键位映射默认预设 Mapper（位于 sys_equipment.control_key_preset）。
 * <p>
 * 该表全局共享，所有租户初始化时回退到 is_default = true 的行。
 */
@Mapper
@SuppressWarnings("SqlResolve")
public interface KeyPresetMapper {

    @Select("SELECT id, name, protocol_version, description, mapping::text AS mapping, " +
            "is_default, created_at, updated_at " +
            "FROM sys_equipment.control_key_preset WHERE id = #{id}")
    KeyPresetDAO getById(@Param("id") String id);

    @Select("SELECT id, name, protocol_version, description, mapping::text AS mapping, " +
            "is_default, created_at, updated_at " +
            "FROM sys_equipment.control_key_preset " +
            "WHERE protocol_version = #{protocolVersion} AND is_default = TRUE LIMIT 1")
    KeyPresetDAO getDefaultByProtocol(@Param("protocolVersion") String protocolVersion);

    @Select("SELECT id, name, protocol_version, description, mapping::text AS mapping, " +
            "is_default, created_at, updated_at " +
            "FROM sys_equipment.control_key_preset " +
            "WHERE (#{protocolVersion} IS NULL OR protocol_version = #{protocolVersion}) " +
            "ORDER BY protocol_version, is_default DESC, id")
    List<KeyPresetDAO> list(@Param("protocolVersion") String protocolVersion);

    /** 启动时种子用：仅当不存在时插入。 */
    @Insert("INSERT INTO sys_equipment.control_key_preset " +
            "(id, name, protocol_version, description, mapping, is_default, created_at, updated_at) " +
            "VALUES (#{dao.id}, #{dao.name}, #{dao.protocolVersion}, #{dao.description}, " +
            "CAST(#{dao.mapping} AS jsonb), #{dao.isDefault}, NOW(), NOW()) " +
            "ON CONFLICT (id) DO NOTHING")
    void insertIfAbsent(@Param("dao") KeyPresetDAO dao);
}

