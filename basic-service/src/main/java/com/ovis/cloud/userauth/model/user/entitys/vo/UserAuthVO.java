package com.ovis.cloud.userauth.model.user.entitys.vo;


import com.ovis.cloud.userauth.model.user.type.UserEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "认证响应（登录/注册返回）")
@Data
public class UserAuthVO {

    @Schema(description = "用户名")
    private String userName;
    @Schema(description = "JWT Token")
    private String token;
    @Schema(description = "真实姓名")
    private String realName;
    @Schema(description = "用户唯一标识")
    private String uniqueId;
    @Schema(description = "邮箱")
    private String email;
    @Schema(description = "用户类型")
    private String userType;

    private UserAuthVO(Builder builder) {
        this.userName = builder.userName;
        this.token = builder.token;
        this.realName = builder.realName;
        this.uniqueId = builder.uniqueId;
        this.email = builder.email;
        this.userType = builder.userType;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String userName;
        private String token;
        private String realName;
        private String uniqueId;
        private String email;
        private String userType;

        public Builder userName(String userName) {
            this.userName = userName;
            return this;
        }

        public Builder token(String token) {
            this.token = token;
            return this;
        }

        public Builder userType(String userEnum) {
            this.userType = userEnum;
            return this;
        }

        public Builder realName(String realName) {
            this.realName = realName;
            return this;
        }

        public Builder uniqueId(String uniqueId) {
            this.uniqueId = uniqueId;
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public UserAuthVO build() {
            return new UserAuthVO(this);
        }
    }
}
