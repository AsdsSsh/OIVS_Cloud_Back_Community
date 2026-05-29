package com.ovis.cloud.userauth.model.user;

import com.ovis.cloud.userauth.model.user.base.UserTenantBase;
import com.ovis.cloud.userauth.model.user.type.UserEnum;

public class UserTenantEnterpriseSub extends UserTenantBase {


    public UserTenantEnterpriseSub() {
        super(UserEnum.TENANT_SUB_ENTERPRISE);
    }
}
