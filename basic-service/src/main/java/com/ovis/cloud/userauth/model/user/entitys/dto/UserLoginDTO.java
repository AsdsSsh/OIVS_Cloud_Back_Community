package com.ovis.cloud.userauth.model.user.entitys.dto;


import com.ovis.cloud.userauth.model.user.type.UserEnum;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "用户登录请求")
public record UserLoginDTO(
        @Schema(description = "用户唯一标识（ID）", example = "abc123")
        String uniqueId,
        @Schema(description = "密码", example = "123456")
        String password,
        @Schema(description = "用户类型", example = "ADMIN")
        UserEnum userEnum){}
