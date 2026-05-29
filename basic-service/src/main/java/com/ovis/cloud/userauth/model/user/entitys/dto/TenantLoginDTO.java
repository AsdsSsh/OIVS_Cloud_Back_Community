package com.ovis.cloud.userauth.model.user.entitys.dto;


import com.ovis.cloud.userauth.model.user.type.UserEnum;
import io.swagger.v3.oas.annotations.media.Schema;

public record TenantLoginDTO(
        @Schema(description = "用户名", example = "tenant1")
        String userName,
        @Schema(description = "密码", example = "123456")
        String password,
        @Schema(description = "用户类型 , 可选: ENTERPRISE/PERSONAL", example = "PERSONAL")
        UserEnum userEnum
){}
