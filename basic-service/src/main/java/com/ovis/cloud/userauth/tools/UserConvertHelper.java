package com.ovis.cloud.userauth.tools;

import com.ovis.cloud.userauth.model.user.entitys.dao.UserAdminDAO;
import com.ovis.cloud.userauth.model.user.entitys.dao.UserTenantDAO;
import com.ovis.cloud.userauth.model.user.entitys.vo.rpc.UserInfoVO;

/**
 * 用户实体转换工具类
 * 将 DAO 转换为 VO
 */
public final class UserConvertHelper {

    private UserConvertHelper() {
    }

    /**
     * UserAdminDAO → UserInfoVO
     */
    public static UserInfoVO toAdminInfoVO(UserAdminDAO dao) {
        return UserInfoVO.builder()
                .id(dao.getId())
                .userName(dao.getUserName())
                .realName(dao.getRealName())
                .email(dao.getEmail())
                .build();
    }

    /**
     * UserTenantDAO → UserInfoVO
     */
    public static UserInfoVO toTenantInfoVO(UserTenantDAO dao) {
        return UserInfoVO.builder()
                .id(dao.getId())
                .userName(dao.getUserName())
                .realName(dao.getRealName())
                .email(dao.getEmail())
                .phone(dao.getPhone())
                .userType(dao.getUserType())
                .tenantId(dao.getTenantId())
                .schemaName(dao.getSchemaName())
                .paymentStatus(dao.getPaymentStatus())
                .build();
    }
}
