package com.ovis.cloud.userauth.model.user.entitys.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "管理员注册请求")
public record AdminRegisterDTO(
        @Schema(description = "用户名", example = "admin1")
        String userName,
        @Schema(description = "密码", example = "123456")
        String password
){
}
