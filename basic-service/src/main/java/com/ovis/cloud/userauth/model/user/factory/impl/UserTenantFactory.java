package com.ovis.cloud.userauth.model.user.factory.impl;


import com.ovis.cloud.userauth.model.user.UserTenantEnterpriseMain;
import com.ovis.cloud.userauth.model.user.UserTenantEnterpriseSub;
import com.ovis.cloud.userauth.model.user.UserTenantPersonal;
import com.ovis.cloud.userauth.model.user.base.UserAdminBase;
import com.ovis.cloud.userauth.model.user.base.UserTenantBase;
import com.ovis.cloud.userauth.model.user.factory.interfaces.AbstractUserFactory;
import com.ovis.cloud.userauth.model.user.type.UserEnum;

public class UserTenantFactory implements AbstractUserFactory {


    @Override
    public UserAdminBase createUserAdmin() {
        throw new UnsupportedOperationException("UserTenantFactory不支持创建UserAdminBase对象");
    }

    public static UserTenantFactory getInstance() {
        return new UserTenantFactory();
    }

    @Override
    public UserTenantBase createUserTenant(UserEnum userEnum) {
        if (UserEnum.TENANT_MAIN_ENTERPRISE.equals(userEnum)) {
            return new UserTenantEnterpriseMain();
        } else if (UserEnum.TENANT_SUB_ENTERPRISE.equals(userEnum)) {
            return new UserTenantEnterpriseSub();
        } else if (UserEnum.TENANT_MAIN_PERSONAL.equals(userEnum)) {
            return new UserTenantPersonal();
        }
        throw new IllegalArgumentException("未知的租户用户类型: " + userEnum);
    }
}
