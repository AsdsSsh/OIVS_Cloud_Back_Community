package com.ovis.cloud.userauth.model.user.factory.interfaces;


import com.ovis.cloud.userauth.model.user.base.UserAdminBase;
import com.ovis.cloud.userauth.model.user.base.UserTenantBase;
import com.ovis.cloud.userauth.model.user.factory.impl.UserAdminFactory;
import com.ovis.cloud.userauth.model.user.factory.impl.UserTenantFactory;
import com.ovis.cloud.userauth.model.user.type.UserEnum;

public interface AbstractUserFactory {
    UserAdminBase createUserAdmin();
    UserTenantBase createUserTenant(UserEnum userEnum);

    public static AbstractUserFactory getFactory(UserEnum userType) {
        if (UserEnum.ADMIN.equals(userType)) {
            return UserAdminFactory.getInstance();
        } else if (UserEnum.TENANT.equals(userType)) {
            return UserTenantFactory.getInstance();
        }
        throw new IllegalArgumentException("未知的用户类型: " + userType);
    }
}
