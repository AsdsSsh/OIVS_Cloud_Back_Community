package com.ovis.cloud.userauth.mapper;


import com.ovis.cloud.userauth.model.user.entitys.dao.UserAdminDAO;
import com.ovis.cloud.userauth.model.user.entitys.dao.UserTenantDAO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
@SuppressWarnings("SqlResolve")
public interface AuthMapper {

    //查询

    @Select("SELECT * FROM sys_userauth.user_admin WHERE id = #{id}")
    UserAdminDAO getUserAdminById(String id);

    @Select("SELECT * FROM sys_userauth.user_tenant WHERE id = #{id}")
    UserTenantDAO getUserTenantById(String id);

    @Select("SELECT * FROM sys_userauth.user_tenant WHERE email = #{email}")
    UserTenantDAO getUserTenantByEmail(String email);

    @Select("SELECT * FROM sys_userauth.user_admin WHERE email = #{email}")
    UserAdminDAO getUserAdminByEmail(String email);

    @Select("SELECT * FROM sys_userauth.user_admin WHERE user_name = #{userName}")
    UserAdminDAO getUserAdminByUserName(String userName);

    @Select("SELECT * FROM sys_userauth.user_tenant WHERE user_name = #{userName}")
    UserTenantDAO getUserTenantByUserName(String userName);

    //列表查询（分页）

    @Select("SELECT * FROM sys_userauth.user_admin ORDER BY id LIMIT #{size} OFFSET #{offset}")
    List<UserAdminDAO> listAdminsByPage(@Param("offset") Integer offset, @Param("size") Integer size);

    @Select("SELECT COUNT(*) FROM sys_userauth.user_admin")
    Long countAdmins();

    @Select("SELECT * FROM sys_userauth.user_tenant ORDER BY id LIMIT #{size} OFFSET #{offset}")
    List<UserTenantDAO> listTenantsByPage(@Param("offset") Integer offset, @Param("size") Integer size);

    @Select("SELECT COUNT(*) FROM sys_userauth.user_tenant")
    Long countTenants();

    //新增

    @Insert("INSERT INTO sys_userauth.user_tenant " +
            "(id, user_name, password, real_name, email, phone, user_type, tenant_id, schema_name, payment_status, version) " +
            "VALUES (#{id}, #{userName}, #{password}, #{realName}, #{email}, #{phone}, CAST(#{userType} AS sys_userauth.tenant_type_enum), #{tenantId}, #{schemaName}, #{paymentStatus}, CAST(#{version} AS sys_userauth.version_enum))")
    void insertTenant(UserTenantDAO dao);

    @Insert("INSERT INTO sys_userauth.user_admin " +
            "(id, user_name, password, real_name, email) " +
            "VALUES (#{id}, #{userName}, #{password}, #{realName}, #{email})")
    void insertAdmin(UserAdminDAO dao);

    //  更新购买

    @Update("UPDATE sys_userauth.user_tenant " +
            "SET payment_status = #{paymentStatus}, schema_name = #{schemaName} , version = #{version} " +
            "WHERE id = #{id}")
    void updateTenantPayment(@Param("id") String id,
                            @Param("paymentStatus") String paymentStatus,
                            @Param("schemaName") String schemaName,
                            @Param("version") String version);



    // 根据主账号ID查询子账号ID列表（tenant_id 指向主账号，排除主账号自身）
    @Select("SELECT id FROM sys_userauth.user_tenant WHERE tenant_id = #{userId} AND id != #{userId}")
    List<String> listSonTenantIdsByMainTenantId(String userId);

    // 根据主账号ID查询子账号完整信息列表
    @Select("SELECT * FROM sys_userauth.user_tenant WHERE tenant_id = #{userId} AND id != #{userId}")
    List<UserTenantDAO> listSubTenantsByMainTenantId(String userId);

    // 查询所有已购买（schema_name 非空）的主账号 tenantId，用于启动时批量推送
    @Select("SELECT DISTINCT tenant_id FROM sys_userauth.user_tenant " +
            "WHERE schema_name IS NOT NULL AND schema_name != '' " +
            "AND id = tenant_id")
    List<String> listActiveTenantIds();
}
