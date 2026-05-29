package com.ovis.cloud.userauth.controller;

import com.ovis.cloud.userauth.model.user.entitys.vo.rpc.UserInfoVO;
import com.ovis.cloud.userauth.service.user.UserServiceI;
import model.constants.GlobalMessageEnum;
import model.statics.PageResult;
import model.statics.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@Tag(name = "用户管理", description = "Admin 与 Tenant 用户信息查询接口")
@RestController
@RequestMapping("/auth/user")
public class UserController {

    private final UserServiceI userService;

    public UserController(UserServiceI userService) {
        this.userService = userService;
    }

    /**
     * 根据 ID 获取 Admin 用户信息
     */
    @Operation(summary = "根据ID获取Admin信息", description = "通过管理员ID查询管理员用户详情")
    @GetMapping("/admin/{id}")
    public Result<UserInfoVO> getAdminById(@Parameter(description = "管理员ID") @PathVariable String id) {
        if (id == null || id.isBlank()) {
            return new Result<UserInfoVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return userService.getAdminById(id);
    }

    /**
     * 分页获取 Admin 用户列表
     */
    @Operation(summary = "分页获取Admin列表", description = "分页查询管理员用户列表")
    @GetMapping("/admin/list")
    public Result<PageResult<UserInfoVO>> listAdminsByPage(
            @Parameter(description = "页码，从1开始") @RequestParam(defaultValue = "1") Integer page,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") Integer size) {
        return userService.listAdminsByPage(page, size);
    }

    /**
     * 根据邮箱获取 Admin 用户信息
     */
    @Operation(summary = "根据邮箱获取Admin信息", description = "通过邮箱查询管理员用户详情")
    @GetMapping("/admin/email/{email}")
    public Result<UserInfoVO> getAdminByEmail(@Parameter(description = "管理员邮箱") @PathVariable String email) {
        if (email == null || email.isBlank()) {
            return new Result<UserInfoVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return userService.getAdminByEmail(email);
    }

    /**
     * 根据 ID 获取 Tenant 用户信息
     */
    @Operation(summary = "根据ID获取Tenant信息", description = "通过租户ID查询租户用户详情")
    @GetMapping("/tenant/{id}")
    public Result<UserInfoVO> getTenantById(@Parameter(description = "租户ID") @PathVariable String id) {
        if (id == null || id.isBlank()) {
            return new Result<UserInfoVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return userService.getTenantById(id);
    }

    /**
     * 分页获取 Tenant 用户列表
     */
    @Operation(summary = "分页获取Tenant列表", description = "分页查询租户用户列表")
    @GetMapping("/tenant/list")
    public Result<PageResult<UserInfoVO>> listTenantsByPage(
            @Parameter(description = "页码，从1开始") @RequestParam(defaultValue = "1") Integer page,
            @Parameter(description = "每页大小") @RequestParam(defaultValue = "10") Integer size) {
        return userService.listTenantsByPage(page, size);
    }

    /**
     * 根据邮箱获取 Tenant 用户信息
     */
    @Operation(summary = "根据邮箱获取Tenant信息", description = "通过邮箱查询租户用户详情")
    @GetMapping("/tenant/email/{email}")
    public Result<UserInfoVO> getTenantByEmail(@Parameter(description = "租户邮箱") @PathVariable String email) {
        if (email == null || email.isBlank()) {
            return new Result<UserInfoVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return userService.getTenantByEmail(email);
    }

    /**
     * 查询当前主账号下的子账号信息列表（从 token 中获取 userId）
     * TODO 子账号的查询方式以及存储方式暂时没有确定，目前是与主账号同表，另外一个选择是放在主账号架构下的子表中，后续根据实际情况调整
     */
    @Operation(summary = "查询子账号信息列表", description = "主账号查询自己下属的子账号信息列表，非主账号返回无权限")
    @GetMapping("/tenant/sub-list")
    public Result<List<UserInfoVO>> getSubTenants(@RequestHeader("X-User-Id") String userId) {
        return userService.getSubTenantsByCurrentUser(userId);
    }
}
