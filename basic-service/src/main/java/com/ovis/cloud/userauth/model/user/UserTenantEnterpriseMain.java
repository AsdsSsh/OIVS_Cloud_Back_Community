package com.ovis.cloud.userauth.model.user;

import com.ovis.cloud.userauth.model.user.base.UserTenantBase;
import com.ovis.cloud.userauth.model.user.type.UserEnum;

public class UserTenantEnterpriseMain extends UserTenantBase {

    public UserTenantEnterpriseMain() {
        super(UserEnum.TENANT_MAIN_ENTERPRISE);
    }
}
