package com.ovis.cloud.userauth.model.user;


import com.ovis.cloud.userauth.model.user.base.UserTenantBase;
import com.ovis.cloud.userauth.model.user.type.UserEnum;

public class UserTenantPersonal extends UserTenantBase {


    public UserTenantPersonal() {
        super(UserEnum.TENANT_MAIN_PERSONAL);
    }
}
