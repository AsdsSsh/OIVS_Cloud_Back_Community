package com.ovis.cloud.equipment.mapper;

import com.ovis.cloud.equipment.model.dao.EquipmentTemplateDAO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
@SuppressWarnings("SqlResolve")
public interface EquipmentTemplateMapper {


    @Select("SELECT * FROM ${schema}.${table} WHERE id = #{id}")
    EquipmentTemplateDAO getById(@Param("id") String id,
                                 @Param("schema") String schema,
                                 @Param("table") String table);

    @Select("SELECT * FROM ${schema}.${table} WHERE name = #{name} AND tenant_id = #{tenantId}")
    EquipmentTemplateDAO getByNameAndTenantId(@Param("name") String name,
                                              @Param("tenantId") String tenantId,
                                              @Param("schema") String schema,
                                              @Param("table") String table);

    @Select("SELECT * FROM ${schema}.${table} WHERE tenant_id = #{tenantId} ORDER BY created_at DESC LIMIT #{size} OFFSET #{offset}")
    List<EquipmentTemplateDAO> listByTenantId(@Param("tenantId") String tenantId,
                                              @Param("offset") Integer offset,
                                              @Param("size") Integer size,
                                              @Param("schema") String schema,
                                              @Param("table") String table);

    @Select("SELECT COUNT(*) FROM ${schema}.${table} WHERE tenant_id = #{tenantId}")
    Long countByTenantId(@Param("tenantId") String tenantId,
                         @Param("schema") String schema,
                         @Param("table") String table);

    // ========== 多租户批量查询（主账号 + 子账号） ==========

    @Select("<script>" +
            "SELECT * FROM ${schema}.${table} WHERE tenant_id IN " +
            "<foreach collection='tenantIds' item='tid' open='(' separator=',' close=')'>" +
            "#{tid}" +
            "</foreach>" +
            " ORDER BY created_at DESC LIMIT #{size} OFFSET #{offset}" +
            "</script>")
    List<EquipmentTemplateDAO> listByTenantIds(@Param("tenantIds") List<String> tenantIds,
                                                @Param("offset") Integer offset,
                                                @Param("size") Integer size,
                                                @Param("schema") String schema,
                                                @Param("table") String table);

    @Select("<script>" +
            "SELECT COUNT(*) FROM ${schema}.${table} WHERE tenant_id IN " +
            "<foreach collection='tenantIds' item='tid' open='(' separator=',' close=')'>" +
            "#{tid}" +
            "</foreach>" +
            "</script>")
    Long countByTenantIds(@Param("tenantIds") List<String> tenantIds,
                          @Param("schema") String schema,
                          @Param("table") String table);

    // ========== 新增 ==========

    @Insert("INSERT INTO ${schema}.${table} " +
            "(id, name, type, description, protocol, image, data_model, tenant_id, created_at, updated_at) " +
            "VALUES (#{dao.id}, #{dao.name}, #{dao.type}, #{dao.description}, CAST(#{dao.protocol} AS jsonb), #{dao.image}, CAST(#{dao.dataModel} AS jsonb), #{dao.tenantId}, NOW(), NOW())")
    void insert(@Param("dao") EquipmentTemplateDAO dao,
                @Param("schema") String schema,
                @Param("table") String table);

    // ========== 更新 ==========

    @Update("UPDATE ${schema}.${table} SET " +
            "name = #{dao.name}, type = #{dao.type}, description = #{dao.description}, " +
            "protocol = CAST(#{dao.protocol} AS jsonb), image = #{dao.image}, " +
            "data_model = CAST(#{dao.dataModel} AS jsonb), updated_at = NOW() " +
            "WHERE id = #{dao.id}")
    void update(@Param("dao") EquipmentTemplateDAO dao,
                @Param("schema") String schema,
                @Param("table") String table);

    // ========== 删除 ==========

    @Delete("DELETE FROM ${schema}.${table} WHERE id = #{id}")
    void deleteById(@Param("id") String id,
                    @Param("schema") String schema,
                    @Param("table") String table);
}
