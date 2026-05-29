package com.ovis.cloud.userauth.model.user.entitys.factory;

import com.ovis.cloud.userauth.model.user.entitys.vo.AdminAuthVO;

public class UserRegisterFactory {


    public static UserRegisterFactory getInstance() {
        return new UserRegisterFactory();
    }

    private UserRegisterFactory() {}

    public AdminAuthVO.Builder createAdminAuthVOBuilder() {
        return AdminAuthVO.builder();
    }
}
