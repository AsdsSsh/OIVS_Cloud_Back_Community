package com.ovis.cloud.userauth.model.user.entitys.vo;


import com.ovis.cloud.userauth.model.user.type.UserEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "认证响应（登录/注册返回）")
@Data
public class AdminAuthVO {

    @Schema(description = "用户名")
    private String userName;
    @Schema(description = "JWT Token")
    private String token;
    @Schema(description = "用户类型")
    private String userType;
    @Schema(description = "ID")
    private String adminId;

    private AdminAuthVO(Builder builder) {
        this.userName = builder.userName;
        this.token = builder.token;
        this.userType = builder.userType;
        this.adminId = builder.adminId;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String userName;
        private String token;
        private String userType;
        private String adminId;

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


        public Builder adminId(String adminId) {
            this.adminId = adminId;
            return this;
        }



        public AdminAuthVO build() {
            return new AdminAuthVO(this);
        }
    }
}
