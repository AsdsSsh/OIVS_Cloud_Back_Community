package com.ovis.cloud.userauth.model.user.factory.impl;


import com.ovis.cloud.userauth.model.user.UserAdmin;
import com.ovis.cloud.userauth.model.user.base.UserAdminBase;
import com.ovis.cloud.userauth.model.user.base.UserTenantBase;
import com.ovis.cloud.userauth.model.user.factory.interfaces.AbstractUserFactory;
import com.ovis.cloud.userauth.model.user.type.UserEnum;

public class UserAdminFactory implements AbstractUserFactory {


    @Override
    public UserAdminBase createUserAdmin() {
        return new UserAdmin();
    }


    private UserAdminFactory() {
        super();
    }


    @Override
    public UserTenantBase createUserTenant(UserEnum userEnum) {
        throw new UnsupportedOperationException("UserAdminFactory不支持创建UserTenantBase对象");
    }

    public static UserAdminFactory getInstance() {
        return new UserAdminFactory();
    }
}
