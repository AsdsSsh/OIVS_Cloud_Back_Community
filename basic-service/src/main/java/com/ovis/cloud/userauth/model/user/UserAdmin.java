package com.ovis.cloud.userauth.model.user;

import com.ovis.cloud.userauth.model.user.base.UserAdminBase;
import com.ovis.cloud.userauth.model.user.type.UserEnum;

public class UserAdmin extends UserAdminBase {

    public UserAdmin() {
        super(UserEnum.ADMIN);
    }

}
