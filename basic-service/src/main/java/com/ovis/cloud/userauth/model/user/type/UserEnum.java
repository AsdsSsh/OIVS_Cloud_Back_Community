package com.ovis.cloud.userauth.model.user.type;


import lombok.Getter;

@Getter
public enum UserEnum {

    ADMIN("ADMIN" , "管理员", null),
    TENANT("TENANT" , "租户", null),
    ENTERPRISE("ENTERPRISE" , "企业用户", null),
    PERSONAL("PERSONAL" , "个人用户", null),
    TENANT_MAIN_PERSONAL("TENANT_MAIN_PERSONAL" , "个人账号", "PERSONAL"), // 个人无子账号
    TENANT_MAIN_ENTERPRISE("TENANT_MAIN_ENTERPRISE" , "公司租户主账号(管理员)", "ENTERPRISE_MAIN"),
    TENANT_SUB_ENTERPRISE("TENANT_SUB_ENTERPRISE" , "公司租户子账号(非管理员)", "ENTERPRISE_SUB");


    private final String name;
    private final String description;
    /** 对应数据库 sys_userauth.tenant_type_enum 的值 */
    private final String dbType;


    UserEnum(String name, String description, String dbType) {
        this.name = name;
        this.description = description;
        this.dbType = dbType;
    }

    /**
     * tenant_type_enum -> UserEnum
     */
    public static UserEnum fromDbType(String dbType) {
        for (UserEnum e : values()) {
            if (e.dbType != null && e.dbType.equals(dbType)) {
                return e;
            }
        }
        return null;
    }


}
