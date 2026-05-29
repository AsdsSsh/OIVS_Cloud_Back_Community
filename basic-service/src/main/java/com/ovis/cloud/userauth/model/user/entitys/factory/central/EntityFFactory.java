package com.ovis.cloud.userauth.model.user.entitys.factory.central;

import com.ovis.cloud.userauth.model.user.entitys.factory.UserLoginFactory;
import com.ovis.cloud.userauth.model.user.entitys.factory.UserRegisterFactory;

public class EntityFFactory implements EntityAbstractFactory {



    private EntityFFactory() {
        super();
    }

    public static EntityFFactory getInstance() {
        return new EntityFFactory();
    }

    @Override
    public UserLoginFactory getUserLoginFactory() {
        return UserLoginFactory.getInstance();
    }



    @Override
    public UserRegisterFactory getUserRegisterFactory() {
        return UserRegisterFactory.getInstance();
    }
}
