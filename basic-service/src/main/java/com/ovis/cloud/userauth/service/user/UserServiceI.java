package com.ovis.cloud.userauth.service.user;

import com.ovis.cloud.userauth.model.user.entitys.vo.rpc.UserInfoVO;
import model.statics.PageResult;
import model.statics.Result;

import java.util.List;


public interface UserServiceI {

    /**
     * 根据 ID 获取 Admin 用户信息
     */
    Result<UserInfoVO> getAdminById(String id);

    /**
     * 根据邮箱获取 Admin 用户信息
     */
    Result<UserInfoVO> getAdminByEmail(String email);

    /**
     * 根据 ID 获取 Tenant 用户信息
     */
    Result<UserInfoVO> getTenantById(String id);

    /**
     * 根据邮箱获取 Tenant 用户信息
     */
    Result<UserInfoVO> getTenantByEmail(String email);

    /**
     * 分页获取 Admin 用户列表
     */
    Result<PageResult<UserInfoVO>> listAdminsByPage(Integer page, Integer size);

    /**
     * 分页获取 Tenant 用户列表
     */
    Result<PageResult<UserInfoVO>> listTenantsByPage(Integer page, Integer size);


    /**
     * 根据主账号ID获取子账号ID列表，确保传入为主账号ID
     */
    Result<List<String>> getSonTenantIdByMainTenantId(String userId);

    /**
     * 根据当前登录用户ID获取其子账号信息列表，如果不是主账号则返回无权限
     */
    Result<List<UserInfoVO>> getSubTenantsByCurrentUser(String userId);
}
