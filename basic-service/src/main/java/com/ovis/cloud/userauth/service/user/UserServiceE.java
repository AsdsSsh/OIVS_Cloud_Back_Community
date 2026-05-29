package com.ovis.cloud.userauth.service.user;

import com.ovis.cloud.userauth.mapper.AuthMapper;
import com.ovis.cloud.userauth.model.enums.UserAuthMessageEnum;
import com.ovis.cloud.userauth.model.user.entitys.dao.UserAdminDAO;
import com.ovis.cloud.userauth.model.user.entitys.dao.UserTenantDAO;
import com.ovis.cloud.userauth.model.user.entitys.vo.rpc.UserInfoVO;
import com.ovis.cloud.userauth.tools.UserConvertHelper;
import model.statics.PageResult;
import model.statics.Result;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserServiceE implements UserServiceI {

    private final AuthMapper authMapper;

    public UserServiceE(AuthMapper authMapper) {
        this.authMapper = authMapper;
    }

    @Override
    public Result<UserInfoVO> getAdminById(String id) {
        UserAdminDAO dao = authMapper.getUserAdminById(id);
        if (dao == null) {
            return new Result<UserInfoVO>().error(UserAuthMessageEnum.USER_NOT_FOUND.getMessage());
        }
        return new Result<UserInfoVO>().success(UserConvertHelper.toAdminInfoVO(dao));
    }

    @Override
    public Result<UserInfoVO> getAdminByEmail(String email) {
        UserAdminDAO dao = authMapper.getUserAdminByEmail(email);
        if (dao == null) {
            return new Result<UserInfoVO>().error(UserAuthMessageEnum.USER_NOT_FOUND.getMessage());
        }
        return new Result<UserInfoVO>().success(UserConvertHelper.toAdminInfoVO(dao));
    }

    @Override
    public Result<UserInfoVO> getTenantById(String id) {
        UserTenantDAO dao = authMapper.getUserTenantById(id);
        if (dao == null) {
            return new Result<UserInfoVO>().error(UserAuthMessageEnum.USER_NOT_FOUND.getMessage());
        }
        return new Result<UserInfoVO>().success(UserConvertHelper.toTenantInfoVO(dao));
    }

    @Override
    public Result<UserInfoVO> getTenantByEmail(String email) {
        UserTenantDAO dao = authMapper.getUserTenantByEmail(email);
        if (dao == null) {
            return new Result<UserInfoVO>().error(UserAuthMessageEnum.USER_NOT_FOUND.getMessage());
        }
        return new Result<UserInfoVO>().success(UserConvertHelper.toTenantInfoVO(dao));
    }

    @Override
    public Result<PageResult<UserInfoVO>> listAdminsByPage(Integer page, Integer size) {
        int offset = (page - 1) * size;
        Long total = authMapper.countAdmins();
        List<UserInfoVO> records = authMapper.listAdminsByPage(offset, size)
                .stream().map(UserConvertHelper::toAdminInfoVO).toList();
        return new Result<PageResult<UserInfoVO>>().success(PageResult.of(records, total, page, size));
    }

    @Override
    public Result<PageResult<UserInfoVO>> listTenantsByPage(Integer page, Integer size) {
        int offset = (page - 1) * size;
        Long total = authMapper.countTenants();
        List<UserInfoVO> records = authMapper.listTenantsByPage(offset, size)
                .stream().map(UserConvertHelper::toTenantInfoVO).toList();
        return new Result<PageResult<UserInfoVO>>().success(PageResult.of(records, total, page, size));
    }


    @Override
    public Result<List<String>> getSonTenantIdByMainTenantId(String userId) {
        List<String> sonTenantIds = authMapper.listSonTenantIdsByMainTenantId(userId);
        return new Result<List<String>>().success(sonTenantIds);
    }

    @Override
    public Result<List<UserInfoVO>> getSubTenantsByCurrentUser(String userId) {
        // 1. 查询当前用户信息
        UserTenantDAO dao = authMapper.getUserTenantById(userId);
        if (dao == null) {
            return new Result<List<UserInfoVO>>().error(UserAuthMessageEnum.USER_NOT_FOUND.getMessage());
        }

        // 2. 判断是否为主账号
        String userType = dao.getUserType();
        if (!"TENANT_MAIN_ENTERPRISE".equals(userType) && !"TENANT_MAIN_PERSONAL".equals(userType)) {
            return new Result<List<UserInfoVO>>().error(UserAuthMessageEnum.NOT_MAIN_ACCOUNT.getMessage());
        }

        // 3. 查询子账号信息列表
        List<UserInfoVO> subTenants = authMapper.listSubTenantsByMainTenantId(userId)
                .stream()
                .map(UserConvertHelper::toTenantInfoVO)
                .toList();
        return new Result<List<UserInfoVO>>().success(subTenants);
    }
}
