package com.ovis.cloud.userauth.controller;


import com.ovis.cloud.userauth.model.enums.UserAuthMessageEnum;
import com.ovis.cloud.userauth.model.user.entitys.dto.*;
import com.ovis.cloud.userauth.model.user.entitys.vo.AdminAuthVO;
import com.ovis.cloud.userauth.model.user.entitys.vo.UserAuthVO;
import com.ovis.cloud.userauth.model.user.type.UserEnum;
import com.ovis.cloud.userauth.service.auth.AuthServiceI;
import model.constants.GlobalMessageEnum;
import model.statics.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "认证管理", description = "管理员与租户的登录、注册接口")
@RestController
@RequestMapping("/auth")
public class AuthController {


    private final AuthServiceI loginService;

    public AuthController(AuthServiceI loginService) {
        this.loginService = loginService;
    }

    @Operation(summary = "管理员登录", description = "通过用户名和密码进行管理员登录")
    @PostMapping("/admin/login")
    public Result<UserAuthVO> login(@RequestBody AdminLoginDTO adminLoginDTO) {
        if (adminLoginDTO.userName() == null || adminLoginDTO.password() == null) {
            return new Result<UserAuthVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return loginService.adminLogin(adminLoginDTO);
    }

    @Operation(summary = "租户登录", description = "通过用户名和密码进行租户登录")
    @PostMapping("/tenant/login")
    public Result<UserAuthVO> tenantLogin(@RequestBody TenantLoginDTO tenantLoginDTO) {
        System.out.println("1" + tenantLoginDTO.userEnum().getName());
        if  (tenantLoginDTO.userName() == null || tenantLoginDTO.password() == null) {
            return new Result<UserAuthVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        switch (tenantLoginDTO.userEnum()) {
            case UserEnum.ENTERPRISE -> {
                // 这里给一个默认userEnum 后续在Service层中会确认是否正确
                tenantLoginDTO = new TenantLoginDTO(tenantLoginDTO.userName() , tenantLoginDTO.password() , UserEnum.TENANT_MAIN_ENTERPRISE);
            }
            case UserEnum.PERSONAL -> {
                tenantLoginDTO = new TenantLoginDTO(tenantLoginDTO.userName() , tenantLoginDTO.password() , UserEnum.TENANT_MAIN_PERSONAL);
            }
            default -> {
                System.out.println("1" + tenantLoginDTO.userEnum().getName());
                return new Result<UserAuthVO>().unAuth(GlobalMessageEnum.UNSUPPORTED_TYPE.getStatusMessage());
            }
        }
        return loginService.tenantLogin(tenantLoginDTO);
    }


    @Operation(summary = "租户注册", description = "注册租户")
    @PostMapping("/tenant/register")
    public Result<UserAuthVO> tenantRegister(@RequestBody UserRegisterDTO userRegisterDTO) {
        if (userRegisterDTO.password() == null || userRegisterDTO.userName() == null
        || userRegisterDTO.email() == null) {
            return new Result<UserAuthVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        // 校验
        switch (userRegisterDTO.userEnum()) {
            case TENANT_SUB_ENTERPRISE -> {
                if (userRegisterDTO.tenantId() == null || userRegisterDTO.tenantId().isBlank()) {
                    return new Result<UserAuthVO>().error(UserAuthMessageEnum.SUB_ACCOUNT_TENANT_ID_REQUIRED.getMessage());
                }
            }
            case TENANT_MAIN_PERSONAL , TENANT_MAIN_ENTERPRISE -> {
                // 主账号注册，Schema 在购买接口中分配
            }
            default -> {
                return new Result<UserAuthVO>().unAuth(GlobalMessageEnum.UNSUPPORTED_TYPE.getStatusMessage());
            }
        }
        return loginService.tenantRegister(userRegisterDTO);
    }

    @Operation(summary = "管理员注册", description = "注册管理员账号，仅需用户名和密码")
    @PostMapping("/admin/register")
    public Result<AdminAuthVO> adminRegister(@RequestBody AdminRegisterDTO adminRegisterDTO) {
        if (adminRegisterDTO.password() == null || adminRegisterDTO.userName() == null) {
            return new Result<AdminAuthVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return loginService.adminRegister(adminRegisterDTO);
    }





}
