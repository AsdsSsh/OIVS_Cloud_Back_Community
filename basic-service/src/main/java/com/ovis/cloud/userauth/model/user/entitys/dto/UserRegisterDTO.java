package com.ovis.cloud.userauth.model.user.entitys.dto;


import com.ovis.cloud.userauth.model.user.type.UserEnum;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "租户注册请求")
public record UserRegisterDTO(
        @Schema(description = "用户名", requiredMode = Schema.RequiredMode.REQUIRED, example = "tenant1")
        String userName,
        @Schema(description = "密码", requiredMode = Schema.RequiredMode.REQUIRED, example = "123456")
        String password,
        @Schema(description = "邮箱", requiredMode = Schema.RequiredMode.REQUIRED, example = "tenant@example.com")
        String email,
        @Schema(description = "手机号", example = "13800138000")
        String phone,
        @Schema(description = "真实姓名", example = "张三")
        String realName,
        @Schema(description = "可选: TENANT_MAIN_PERSONAL/TENANT_MAIN_ENTERPRISE/TENANT_SUB_ENTERPRISE",
                requiredMode = Schema.RequiredMode.REQUIRED,
                example = "ENTERPRISE",
        allowableValues = {"TENANT_MAIN_PERSONAL", "TENANT_MAIN_ENTERPRISE" , "TENANT_SUB_ENTERPRISE"} )
        UserEnum userEnum,
        @Schema(description = "主账号租户ID（仅企业子账号注册时必填）", example = "abc123")
        String tenantId
) {}
