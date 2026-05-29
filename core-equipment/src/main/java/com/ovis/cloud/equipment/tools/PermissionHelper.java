package com.ovis.cloud.equipment.tools;

import com.ovis.cloud.equipment.grpc.UserGrpcClient;
import com.ovis.cloud.grpc.user.UserInfoResponse;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 租户权限校验
 * 权限规则：
 * 1. userId == resourceTenantId → 本人资源，放行
 * 2. userId 是主账号 且 resourceTenantId 是其子账号 → 放行
 * 3. 其余情况 → 无权限
 */
@Component
public final class PermissionHelper {

    private final UserGrpcClient userGrpcClient;

    public PermissionHelper(UserGrpcClient userGrpcClient) {
        this.userGrpcClient = userGrpcClient;
    }

    /**
     * 校验当前用户是否有权操作指定 tenantId 的资源
     * @param userId           当前登录用户ID
     * @param resourceTenantId 资源所属的 tenantId
     * @return 这里反转了权限逻辑，返回 true 表示无权限，false 表示有权限，方便在 Service 层直接使用 if 判断
     */
    public boolean hasPermission(String userId, String resourceTenantId) {
        // 如果是自己的资源
        if (userId.equals(resourceTenantId)) {
            return false;
        }

        // 查询当前用户信息
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return true;
        }

        // 只有主账号才能操作子账号的资源
        if (isMainAccount(currentUser)) {
            List<String> subIds = userGrpcClient.getSubUserIdsByUserId(userId).getUserIdsList();
            return !subIds.contains(resourceTenantId);
        }

        return true;
    }

    public boolean isMainAccount(UserInfoResponse user) {
        String userType = user.getUserType();
        return "TENANT_MAIN_ENTERPRISE".equals(userType) || "TENANT_MAIN_PERSONAL".equals(userType);
    }
}

