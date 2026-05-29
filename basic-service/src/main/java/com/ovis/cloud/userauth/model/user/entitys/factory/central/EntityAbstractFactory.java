package com.ovis.cloud.userauth.model.user.entitys.factory.central;

import com.ovis.cloud.userauth.model.user.entitys.factory.UserLoginFactory;
import com.ovis.cloud.userauth.model.user.entitys.factory.UserRegisterFactory;

public interface EntityAbstractFactory {

    UserLoginFactory getUserLoginFactory();

    UserRegisterFactory getUserRegisterFactory();
}
