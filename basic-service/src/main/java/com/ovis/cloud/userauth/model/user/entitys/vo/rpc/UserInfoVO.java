package com.ovis.cloud.userauth.model.user.entitys.vo.rpc;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "用户信息响应")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserInfoVO {

    @Schema(description = "用户ID")
    private String id;
    @Schema(description = "用户名")
    private String userName;
    @Schema(description = "真实姓名")
    private String realName;
    @Schema(description = "邮箱")
    private String email;
    @Schema(description = "手机号")
    private String phone;
    /** 用户类型（仅 Tenant 有值） */
    @Schema(description = "用户类型（仅 Tenant 有值）")
    private String userType;
    /** 租户 ID（仅 Tenant 有值） */
    @Schema(description = "租户ID（仅 Tenant 有值）")
    private String tenantId;
    /** Schema 名称（仅 Tenant 有值） */
    @Schema(description = "Schema 名称（仅 Tenant 有值）")
    private String schemaName;
    /** 支付状态（仅 Tenant 有值） */
    @Schema(description = "支付状态（仅 Tenant 有值）")
    private String paymentStatus;
}
