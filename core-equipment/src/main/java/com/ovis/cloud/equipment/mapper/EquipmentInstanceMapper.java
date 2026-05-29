package com.ovis.cloud.equipment.mapper;

import com.ovis.cloud.equipment.model.dao.EquipmentInstanceDAO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
@SuppressWarnings("SqlResolve")
public interface EquipmentInstanceMapper {

    // ========== 查询 ==========

    @Select("SELECT * FROM ${schema}.${table} WHERE id = #{id}")
    EquipmentInstanceDAO getById(@Param("id") String id,
                                 @Param("schema") String schema,
                                 @Param("table") String table);

    @Select("SELECT * FROM ${schema}.${table} WHERE template_id = #{templateId} ORDER BY created_at DESC LIMIT #{size} OFFSET #{offset}")
    List<EquipmentInstanceDAO> listByTemplateId(@Param("templateId") String templateId,
                                                @Param("offset") Integer offset,
                                                @Param("size") Integer size,
                                                @Param("schema") String schema,
                                                @Param("table") String table);

    @Select("SELECT COUNT(*) FROM ${schema}.${table} WHERE template_id = #{templateId}")
    Long countByTemplateId(@Param("templateId") String templateId,
                           @Param("schema") String schema,
                           @Param("table") String table);

    // ========== 设备统计（按模板ID） ==========

    @Select("SELECT id FROM ${schema}.${table} WHERE template_id = #{templateId}")
    List<String> listDeviceIdsByTemplateId(@Param("templateId") String templateId,
                                          @Param("schema") String schema,
                                          @Param("table") String table);

    // ========== 设备统计（按租户ID） ==========

    @Select("SELECT COUNT(*) FROM ${schema}.${table} WHERE tenant_id = #{tenantId}")
    Long countByTenantId(@Param("tenantId") String tenantId,
                         @Param("schema") String schema,
                         @Param("table") String table);

    @Select("SELECT id FROM ${schema}.${table} WHERE tenant_id = #{tenantId}")
    List<String> listDeviceIdsByTenantId(@Param("tenantId") String tenantId,
                                        @Param("schema") String schema,
                                        @Param("table") String table);

    @Select("SELECT COUNT(*) FROM ${schema}.${table} WHERE tenant_id = #{tenantId} AND created_at >= CURRENT_DATE")
    Long countTodayAddedByTenantId(@Param("tenantId") String tenantId,
                                   @Param("schema") String schema,
                                   @Param("table") String table);

    // ========== 多租户统计 ==========

    @Select("<script>" +
            "SELECT COUNT(*) FROM ${schema}.${table} WHERE tenant_id IN " +
            "<foreach collection='tenantIds' item='tid' open='(' separator=',' close=')'>" +
            "#{tid}" +
            "</foreach>" +
            "</script>")
    Long countByTenantIds(@Param("tenantIds") List<String> tenantIds,
                          @Param("schema") String schema,
                          @Param("table") String table);

    @Select("<script>" +
            "SELECT id FROM ${schema}.${table} WHERE tenant_id IN " +
            "<foreach collection='tenantIds' item='tid' open='(' separator=',' close=')'>" +
            "#{tid}" +
            "</foreach>" +
            "</script>")
    List<String> listDeviceIdsByTenantIds(@Param("tenantIds") List<String> tenantIds,
                                         @Param("schema") String schema,
                                         @Param("table") String table);


    @Select("<script>" +
            "SELECT COUNT(*) FROM ${schema}.${table} WHERE tenant_id IN " +
            "<foreach collection='tenantIds' item='tid' open='(' separator=',' close=')'>" +
            "#{tid}" +
            "</foreach>" +
            " AND created_at >= CURRENT_DATE" +
            "</script>")
    Long countTodayAddedByTenantIds(@Param("tenantIds") List<String> tenantIds,
                                    @Param("schema") String schema,
                                    @Param("table") String table);

    // ========== 分页查询 ==========

    @Select("SELECT * FROM ${schema}.${table} WHERE tenant_id = #{tenantId} ORDER BY created_at DESC LIMIT #{size} OFFSET #{offset}")
    List<EquipmentInstanceDAO> listByTenantId(@Param("tenantId") String tenantId,
                                              @Param("offset") Integer offset,
                                              @Param("size") Integer size,
                                              @Param("schema") String schema,
                                              @Param("table") String table);

    @Select("<script>" +
            "SELECT * FROM ${schema}.${table} WHERE tenant_id IN " +
            "<foreach collection='tenantIds' item='tid' open='(' separator=',' close=')'>" +
            "#{tid}" +
            "</foreach>" +
            " ORDER BY created_at DESC LIMIT #{size} OFFSET #{offset}" +
            "</script>")
    List<EquipmentInstanceDAO> listByTenantIds(@Param("tenantIds") List<String> tenantIds,
                                                @Param("offset") Integer offset,
                                                @Param("size") Integer size,
                                                @Param("schema") String schema,
                                                @Param("table") String table);

    // ========== 新增 ==========

    @Insert("INSERT INTO ${schema}.${table} " +
            "(id, name, template_id, type, description, protocol, image, data_model, current_data, location, tags, tenant_id, last_online_time, created_at, updated_at) " +
            "VALUES (#{dao.id}, #{dao.name}, #{dao.templateId}, #{dao.type}, #{dao.description}, CAST(#{dao.protocol} AS jsonb), #{dao.image}, " +
            "CAST(#{dao.dataModel} AS jsonb), CAST(#{dao.currentData} AS jsonb), CAST(#{dao.location} AS jsonb), CAST(#{dao.tags} AS jsonb), " +
            "#{dao.tenantId}, NULL, NOW(), NOW())")
    void insert(@Param("dao") EquipmentInstanceDAO dao,
                @Param("schema") String schema,
                @Param("table") String table);

    // ========== 更新 ==========

    @Update("UPDATE ${schema}.${table} SET " +
            "name = #{dao.name}, template_id = #{dao.templateId}, type = #{dao.type}, description = #{dao.description}, " +
            "protocol = CAST(#{dao.protocol} AS jsonb), image = #{dao.image}, " +
            "data_model = CAST(#{dao.dataModel} AS jsonb), current_data = CAST(#{dao.currentData} AS jsonb), " +
            "location = CAST(#{dao.location} AS jsonb), tags = CAST(#{dao.tags} AS jsonb), updated_at = NOW() " +
            "WHERE id = #{dao.id}")
    void update(@Param("dao") EquipmentInstanceDAO dao,
                @Param("schema") String schema,
                @Param("table") String table);

    // ========== 删除 ==========

    @Delete("DELETE FROM ${schema}.${table} WHERE id = #{id}")
    void deleteById(@Param("id") String id,
                    @Param("schema") String schema,
                    @Param("table") String table);

    @Delete("DELETE FROM ${schema}.${table} WHERE template_id = #{templateId}")
    int deleteByTemplateId(@Param("templateId") String templateId,
                           @Param("schema") String schema,
                           @Param("table") String table);
}
