package com.ovis.cloud.userauth.model.enums;

import lombok.Getter;

@Getter
public enum UserAuthMessageEnum {

    //  登录
    USER_NOT_FOUND("USER_NOT_FOUND", "用户不存在"),
    PASSWORD_INCORRECT("PASSWORD_INCORRECT", "密码错误"),

    // 注册
    USERNAME_ALREADY_REGISTERED("USERNAME_ALREADY_REGISTERED", "该用户名已被注册"),
    EMAIL_ALREADY_REGISTERED("EMAIL_ALREADY_REGISTERED", "该邮箱已注册"),
    SUB_ACCOUNT_TENANT_ID_REQUIRED("SUB_ACCOUNT_TENANT_ID_REQUIRED", "子账号注册必须提供主账号 tenantId"),
    MAIN_ACCOUNT_NOT_FOUND("MAIN_ACCOUNT_NOT_FOUND", "主账号不存在"),
    TENANT_ID_NOT_ENTERPRISE_MAIN("TENANT_ID_NOT_ENTERPRISE_MAIN", "指定的 tenantId 不是企业主账号"),
    UNSUPPORTED_USER_TYPE("UNSUPPORTED_USER_TYPE", "不支持的用户类型"),

    // 购买
    TENANT_NOT_FOUND("TENANT_NOT_FOUND", "租户不存在"),
    ONLY_MAIN_ACCOUNT_CAN_PURCHASE("ONLY_MAIN_ACCOUNT_CAN_PURCHASE", "只有主账号才能购买套餐"),
    ALREADY_PURCHASED("ALREADY_PURCHASED", "该租户已购买套餐"),
    PAYMENT_TYPE_REQUIRED("PAYMENT_TYPE_REQUIRED", "请选择有效的套餐类型"),
    SCHEMA_ALREADY_EXISTS("SCHEMA_ALREADY_EXISTS", "Schema 已存在，请联系管理员"),
    PURCHASE_SUCCESS("PURCHASE_SUCCESS", "购买成功"),

    // 权限
    NOT_MAIN_ACCOUNT("NOT_MAIN_ACCOUNT", "当前账号不是主账号，无权查询子账号列表");

    private final String code;
    private final String message;

    UserAuthMessageEnum(String code, String message) {
        this.code = code;
        this.message = message;
    }
}
