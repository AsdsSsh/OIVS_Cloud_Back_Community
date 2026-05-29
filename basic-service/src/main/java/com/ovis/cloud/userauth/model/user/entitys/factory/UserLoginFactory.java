package com.ovis.cloud.userauth.model.user.entitys.factory;


import com.ovis.cloud.userauth.model.user.entitys.vo.UserAuthVO;

public class UserLoginFactory {

     public static UserLoginFactory getInstance() {
         return new UserLoginFactory();
     }

     private UserLoginFactory() {}

     public UserAuthVO.Builder createUserLoginVOBuilder() {
         return UserAuthVO.builder();
     }



}