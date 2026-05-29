package com.ovis.cloud.userauth.model.user.base;

import com.ovis.cloud.userauth.model.user.type.UserEnum;
import lombok.Data;

@Data
public abstract class UserTenantBase {


    private UserEnum userEnum;
    private String userName;
    private String realName;
    private String email;
    private String uniqueId; // 区别于ID
    private String password;


    public UserTenantBase() {
    }
    public UserTenantBase(UserEnum userEnum) {
        this.userEnum = userEnum;
    }
}
