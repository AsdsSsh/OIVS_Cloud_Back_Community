package com.ovis.cloud.userauth.service.auth;


import com.ovis.cloud.userauth.model.user.entitys.dto.*;
import com.ovis.cloud.userauth.model.user.entitys.vo.AdminAuthVO;
import com.ovis.cloud.userauth.model.user.entitys.vo.UserAuthVO;
import model.statics.Result;

public interface AuthServiceI {

    Result<UserAuthVO> adminLogin(AdminLoginDTO adminLoginDTO);

    Result<UserAuthVO> tenantLogin(TenantLoginDTO tenantLoginDTO);

    Result<UserAuthVO> tenantRegister(UserRegisterDTO userRegisterDTO);

    Result<AdminAuthVO> adminRegister(AdminRegisterDTO adminRegisterDTO);
}
