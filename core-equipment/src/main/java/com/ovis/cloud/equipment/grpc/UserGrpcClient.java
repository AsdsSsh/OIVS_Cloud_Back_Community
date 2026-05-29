package com.ovis.cloud.equipment.grpc;

import com.ovis.cloud.grpc.user.*;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Component;

/**
 * gRPC 客户端 —— 远程调用 user-auth
 */
@Component
public class UserGrpcClient {

    @GrpcClient("user-auth-service")
    private UserServiceGrpc.UserServiceBlockingStub userServiceStub;

    /**
     * 根据用户ID查询用户信息
     * @param userId 用户ID
     * @return UserInfoResponse gRPC响应对象
     */
    public UserInfoResponse getUserById(String userId) {
        GetUserByIdRequest request = GetUserByIdRequest.newBuilder()
                .setUserId(userId)
                .build();
        return userServiceStub.getUserById(request);
    }

    /**
     * @param userID 用户ID 主账号ID
     * @return 子账号IDList
     */
    public UserIdListResponse getSubUserIdsByUserId(String userID) {
        GetUserIdByIdRequest request = GetUserIdByIdRequest.newBuilder()
                .setUserId(userID)
                .build();
        return userServiceStub.getUserIdById(request);
    }
}

