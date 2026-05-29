package com.ovis.cloud.userauth.grpc;

import com.ovis.cloud.grpc.user.*;
import com.ovis.cloud.userauth.model.user.entitys.vo.rpc.UserInfoVO;
import com.ovis.cloud.userauth.service.user.UserServiceI;
import model.statics.Result;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.List;

/**
 * gRPC 服务端
 */
@GrpcService
public class UserGrpcService extends UserServiceGrpc.UserServiceImplBase {

    private final UserServiceI userService;

    public UserGrpcService(UserServiceI userService) {
        this.userService = userService;
    }

    @Override
    public void getUserIdById(GetUserIdByIdRequest request ,
                              StreamObserver<UserIdListResponse> responseObserver) {
        Result<List<String>> result = userService.getSonTenantIdByMainTenantId(request.getUserId());

        UserIdListResponse response;

        if (result.getState() == 200 && result.getReceive() != null) {
            response = UserIdListResponse.newBuilder()
                    .addAllUserIds(result.getReceive())
                    .build();
        } else {
            response = UserIdListResponse.newBuilder()
                    .build();
        }

        responseObserver.onNext(response);
        responseObserver.onCompleted();

    }



    @Override
    public void getUserById(GetUserByIdRequest request,
                            StreamObserver<UserInfoResponse> responseObserver) {

        Result<UserInfoVO> result = userService.getTenantById(request.getUserId());

        UserInfoResponse response;

        if (result.getState() == 200 && result.getReceive() != null) {
            UserInfoVO vo = result.getReceive();
            response = UserInfoResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("success")
                    .setId(nullToEmpty(vo.getId()))
                    .setUserName(nullToEmpty(vo.getUserName()))
                    .setRealName(nullToEmpty(vo.getRealName()))
                    .setEmail(nullToEmpty(vo.getEmail()))
                    .setPhone(nullToEmpty(vo.getPhone()))
                    .setTenantId(nullToEmpty(vo.getTenantId()))
                    .setSchemaName(nullToEmpty(vo.getSchemaName()))
                    .setPaymentStatus(nullToEmpty(vo.getPaymentStatus()))
                    .setUserType(nullToEmpty(vo.getUserType()))
                    .build();
        } else {
            response = UserInfoResponse.newBuilder()
                    .setSuccess(false)
                    .setMessage(result.getDescription() != null ? result.getDescription() : "用户不存在")
                    .build();
        }

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    /**
     * 将 null 转为空字符串，避免 protobuf 赋值时报错
     */
    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

