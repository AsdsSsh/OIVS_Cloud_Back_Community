package model.enums;


import lombok.Getter;

/*
 * @description: 只存储了用户数据库类型的枚举
 */
@Getter
public enum GlobalUserDbEnum {

    TENANT_MAIN_PERSONAL("个人账号", "PERSONAL"), // 个人无子账号
    TENANT_MAIN_ENTERPRISE("公司租户主账号(管理员)", "ENTERPRISE_MAIN"),
    TENANT_SUB_ENTERPRISE("公司租户子账号(非管理员)", "ENTERPRISE_SUB");


    private final String description;
    /** 对应数据库 sys_userauth.tenant_type_enum 的值 */
    private final String dbType;


    GlobalUserDbEnum(String description, String dbType) {
        this.description = description;
        this.dbType = dbType;
    }



}
