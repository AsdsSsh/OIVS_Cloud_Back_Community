package com.ovis.cloud.userauth.service.auth;

import com.ovis.cloud.userauth.mapper.AuthMapper;
import com.ovis.cloud.userauth.model.enums.UserAuthMessageEnum;
import com.ovis.cloud.userauth.model.user.entitys.dao.UserAdminDAO;
import com.ovis.cloud.userauth.model.user.entitys.dao.UserTenantDAO;
import model.enums.PaymentEnum;
import com.ovis.cloud.userauth.model.user.entitys.dto.*;
import com.ovis.cloud.userauth.model.user.entitys.factory.central.EntityFFactory;
import com.ovis.cloud.userauth.model.user.entitys.vo.AdminAuthVO;
import com.ovis.cloud.userauth.model.user.entitys.vo.UserAuthVO;
import com.ovis.cloud.userauth.model.user.type.UserEnum;
import com.ovis.cloud.userauth.tools.IdHelper;
import config.JwtHelper;
import com.ovis.cloud.userauth.tools.PasswordHelper;
import model.constants.GlobalMessageEnum;
import model.statics.Result;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuthServiceE implements AuthServiceI {

    private final AuthMapper authMapper;
    private final JwtHelper jwtHelper;
    private final PasswordHelper passwordHelper;

    public AuthServiceE(AuthMapper authMapper, JwtHelper jwtHelper, PasswordHelper passwordHelper) {
        this.authMapper = authMapper;
        this.jwtHelper = jwtHelper;
        this.passwordHelper = passwordHelper;
    }

    @Override
    public Result<UserAuthVO> adminLogin(AdminLoginDTO adminLoginDTO) {
        UserAdminDAO userAdminDAO = authMapper.getUserAdminByUserName(adminLoginDTO.userName());
        if (userAdminDAO == null) {
            return new Result<UserAuthVO>().error(UserAuthMessageEnum.USER_NOT_FOUND.getMessage());
        }
        if (!passwordHelper.matches(adminLoginDTO.password(), userAdminDAO.getPassword())) {
            return new Result<UserAuthVO>().error(UserAuthMessageEnum.PASSWORD_INCORRECT.getMessage());
        }
        String token = jwtHelper.generateToken(userAdminDAO.getId(), Map.of("role", "admin"));
        return new Result<UserAuthVO>().success(EntityFFactory.getInstance()
                .getUserLoginFactory().createUserLoginVOBuilder()
                .userName(userAdminDAO.getUserName())
                .token(token)
                .email(userAdminDAO.getEmail())
                .realName(userAdminDAO.getRealName())
                .uniqueId(userAdminDAO.getId())
                .build()
        );
    }

    @Override
    public Result<UserAuthVO> tenantLogin(TenantLoginDTO tenantLoginDTO) {
        UserTenantDAO userTenantDAO = authMapper.getUserTenantByUserName(tenantLoginDTO.userName());
        if (userTenantDAO == null) {
            return new Result<UserAuthVO>().error(UserAuthMessageEnum.USER_NOT_FOUND.getMessage());
        }
        switch (tenantLoginDTO.userEnum()) {
            case TENANT_MAIN_ENTERPRISE -> {
                if (!(userTenantDAO.getUserType().equals(UserEnum.TENANT_SUB_ENTERPRISE.getDbType()) || userTenantDAO.getUserType().equals(UserEnum.TENANT_MAIN_ENTERPRISE.getDbType()) )) {
                    return new Result<UserAuthVO>().error(GlobalMessageEnum.UNSUPPORTED_TYPE.getStatusMessage());
                }
                userTenantDAO.setUserType(UserEnum.TENANT_MAIN_ENTERPRISE.getName());
            }
            case TENANT_MAIN_PERSONAL -> {
                if (!userTenantDAO.getUserType().equals(UserEnum.PERSONAL.getName())) {
                    return new Result<UserAuthVO>().error(GlobalMessageEnum.UNSUPPORTED_TYPE.getStatusMessage());
                }
                userTenantDAO.setUserType(UserEnum.TENANT_MAIN_PERSONAL.getName());
            }
            default -> {
                return new Result<UserAuthVO>().error(GlobalMessageEnum.SERVER_ERROR.getStatusMessage());
            }
        }
        if (!passwordHelper.matches(tenantLoginDTO.password(), userTenantDAO.getPassword())) {
            return new Result<UserAuthVO>().error(UserAuthMessageEnum.PASSWORD_INCORRECT.getMessage());
        }
        String token = jwtHelper.generateToken(userTenantDAO.getId(), Map.of(
                "userType", userTenantDAO.getUserType() ,
                "uniqueId" , userTenantDAO.getId()
                )
        );
        return new Result<UserAuthVO>().success(EntityFFactory.getInstance()
                .getUserLoginFactory().createUserLoginVOBuilder()
                .userName(userTenantDAO.getUserName())
                .token(token)
                .email(userTenantDAO.getEmail())
                .realName(userTenantDAO.getRealName())
                .uniqueId(userTenantDAO.getId())
                .userType(userTenantDAO.getUserType()) // 返回的userType为从数据库中获取的type
                .build()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<UserAuthVO> tenantRegister(UserRegisterDTO dto) {

        if (authMapper.getUserTenantByUserName(dto.userName()) != null) {
            return new Result<UserAuthVO>().error(UserAuthMessageEnum.USERNAME_ALREADY_REGISTERED.getMessage());
        }

        if (authMapper.getUserTenantByEmail(dto.email()) != null) {
            return new Result<UserAuthVO>().error(UserAuthMessageEnum.EMAIL_ALREADY_REGISTERED.getMessage());
        }

        String userId = IdHelper.nextId();
        String encodedPassword = passwordHelper.encode(dto.password());

        UserTenantDAO dao;
        switch (dto.userEnum()) {
            // 主账号
            case TENANT_MAIN_ENTERPRISE, TENANT_MAIN_PERSONAL -> {
                dao = UserTenantDAO.builder()
                        .id(userId)
                        .userName(dto.userName())
                        .password(encodedPassword)
                        .realName(dto.realName())
                        .email(dto.email())
                        .phone(dto.phone())
                        .userType(dto.userEnum().getDbType())
                        .tenantId(userId)
                        .paymentStatus(PaymentEnum.UN_PAYED.getPaymentType())
                        .build();

                authMapper.insertTenant(dao);
            }

            // 企业子账号
            case TENANT_SUB_ENTERPRISE -> {
                if (dto.tenantId() == null || dto.tenantId().isBlank()) {
                    return new Result<UserAuthVO>().error(UserAuthMessageEnum.SUB_ACCOUNT_TENANT_ID_REQUIRED.getMessage());
                }
                UserTenantDAO mainTenant = authMapper.getUserTenantById(dto.tenantId());
                if (mainTenant == null) {
                    return new Result<UserAuthVO>().error(UserAuthMessageEnum.MAIN_ACCOUNT_NOT_FOUND.getMessage());
                }
                if (!UserEnum.TENANT_MAIN_ENTERPRISE.getDbType().equals(mainTenant.getUserType())) {
                    return new Result<UserAuthVO>().error(UserAuthMessageEnum.TENANT_ID_NOT_ENTERPRISE_MAIN.getMessage());
                }

                dao = UserTenantDAO.builder()
                        .id(userId)
                        .userName(dto.userName())
                        .password(encodedPassword)
                        .realName(dto.realName())
                        .email(dto.email())
                        .phone(dto.phone())
                        .userType(dto.userEnum().getDbType())
                        .tenantId(dto.tenantId())
                        .schemaName(mainTenant.getSchemaName())
                        .paymentStatus(mainTenant.getPaymentStatus())
                        .build();

                authMapper.insertTenant(dao);
            }

            default -> {
                return new Result<UserAuthVO>().error(UserAuthMessageEnum.UNSUPPORTED_USER_TYPE.getMessage());
            }
        }

        String token = jwtHelper.generateToken(userId, Map.of(
                "role", "tenant",
                "userType", dto.userEnum().getName()
        ));

        return new Result<UserAuthVO>().success(EntityFFactory.getInstance()
                .getUserLoginFactory().createUserLoginVOBuilder()
                .userName(dao.getUserName())
                .token(token)
                .email(dao.getEmail())
                .realName(dao.getRealName())
                .uniqueId(userId)
                .userType(dao.getUserType())
                .build()
        );
    }


    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<AdminAuthVO> adminRegister(AdminRegisterDTO dto) {

        if (authMapper.getUserAdminByUserName(dto.userName()) != null) {
            return new Result<AdminAuthVO>().error(UserAuthMessageEnum.USERNAME_ALREADY_REGISTERED.getMessage());
        }

        String adminId = UUID.randomUUID().toString().replace("-", "");
        UserAdminDAO dao = UserAdminDAO.builder()
                .id(adminId)
                .userName(dto.userName())
                .password(passwordHelper.encode(dto.password()))
                .build();

        authMapper.insertAdmin(dao);

        String token = jwtHelper.generateToken(adminId, Map.of("role", "admin"));

        return new Result<AdminAuthVO>().success(EntityFFactory.getInstance()
                .getUserRegisterFactory().createAdminAuthVOBuilder()
                .userName(dao.getUserName())
                .token(token)
                .adminId(adminId)
                .build()
        );
    }
}
