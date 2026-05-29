package com.ovis.cloud.userauth.model.user.entitys.dao;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserTenantDAO {
    private String id;
    private String userName;
    private String password;
    private String realName;
    private String email;
    private String phone;
    /** 用户类型：TENANT_MAIN_PERSONAL / TENANT_MAIN_ENTERPRISE / TENANT_SUB_ENTERPRISE */
    private String userType;
    /** 主账号 id，主账号自身 tenantId = 自己的 id；子账号 = 所属主账号 id */
    private String tenantId;
    /** 该租户独立 Schema 名称（购买后分配，未购买时为 null） */
    private String schemaName;
    /** 支付状态：UN_PAYED / PERSONAL_SMALL / ENTERPRISE_LARGE … 对应 PaymentEnum */
    private String paymentStatus;
    /** 版本类型：UNACTIVE / SMALL / MIDDLE / LARGE / CUSTOM / PERSONAL 对应 version_enum，默认 UNACTIVE */
    @Builder.Default
    private String version = "UNACTIVE";
}
