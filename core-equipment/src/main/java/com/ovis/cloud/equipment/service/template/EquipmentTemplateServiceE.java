package com.ovis.cloud.equipment.service.template;

import com.ovis.cloud.equipment.grpc.UserGrpcClient;
import com.ovis.cloud.equipment.mapper.EquipmentTemplateMapper;
import com.ovis.cloud.equipment.model.dao.EquipmentTemplateDAO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentTemplateCreateDTO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentTemplateUpdateDTO;
import com.ovis.cloud.equipment.model.enums.EquipmentDbEnum;
import com.ovis.cloud.equipment.model.enums.EquipmentMessageEnum;
import com.ovis.cloud.equipment.model.vo.EquipmentTemplateVO;
import com.ovis.cloud.equipment.tools.EquipmentConvertHelper;
import com.ovis.cloud.equipment.tools.EquipmentServiceHelper;
import com.ovis.cloud.equipment.tools.PermissionHelper;
import com.ovis.cloud.grpc.user.UserInfoResponse;
import model.statics.PageResult;
import model.statics.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;


@Slf4j
@Service
public class EquipmentTemplateServiceE implements EquipmentTemplateServiceI {

    private final EquipmentTemplateMapper templateMapper;
    private final UserGrpcClient userGrpcClient;
    private final PermissionHelper permissionHelper;
    private final EquipmentServiceHelper helper;

    /** 表名常量 */
    private static final String TPL = EquipmentDbEnum.TEMPLATE_TABLE.getValue();

    /** 默认模板图片（图片上传接口暂无，使用假数据） */
    private static final String DEFAULT_TEMPLATE_IMAGE = "https://via.placeholder.com/200x200?text=Template";

    public EquipmentTemplateServiceE(EquipmentTemplateMapper templateMapper,
                                     UserGrpcClient userGrpcClient,
                                     PermissionHelper permissionHelper,
                                     EquipmentServiceHelper helper) {
        this.templateMapper = templateMapper;
        this.userGrpcClient = userGrpcClient;
        this.permissionHelper = permissionHelper;
        this.helper = helper;
    }

    // ==================== CRUD ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<EquipmentTemplateVO> create(EquipmentTemplateCreateDTO dto, String userId) {
        // 权限校验：只能为自己或子账号创建模板
        if (permissionHelper.hasPermission(userId, dto.tenantId())) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        // 校验租户是否存在
        UserInfoResponse userInfoResponse = userGrpcClient.getUserById(dto.tenantId());
        if (userInfoResponse == null || !userInfoResponse.getSuccess()) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        // 检查付费状态
        if (userInfoResponse.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        String schema = userInfoResponse.getSchemaName();
        // 同一租户下模板名称不能重复
        if (templateMapper.getByNameAndTenantId(dto.name(), dto.tenantId(), schema, TPL) != null) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TEMPLATE_NAME_DUPLICATE.getMessage());
        }

        // 这里的switch主要是为了日志记录和未来可能的不同处理逻辑预留，目前三种用户类型在实例创建上权限校验逻辑是一致的，都是只能为自己或子账号创建实例
        switch (userInfoResponse.getUserType()) {
            case "PERSONAL", "ENTERPRISE_MAIN" -> {
                // 主账号数据直接定位到Schema即可
                log.info("主账号创建模板, tenantId={}, schema={}", dto.tenantId(), schema);
            }
            case "ENTERPRISE_SUB" -> {
                // 子账号需要定位到Schema.table
                // 但是table是确定的
                log.info("子账号创建模板, tenantId={}, schema={}", dto.tenantId(), schema);
            }
            default -> {
                // 如果执行到这里说明我们的系统有大问题！
                log.error("超出预期的行为, 发现未知的用户类型: {}", userInfoResponse.getUserType());
            }
        }

        String id = UUID.randomUUID().toString().replace("-", "");
        String image = (dto.image() != null && !dto.image().isBlank()) ? dto.image() : DEFAULT_TEMPLATE_IMAGE;

        EquipmentTemplateDAO dao = EquipmentTemplateDAO.builder()
                .id(id)
                .name(dto.name())
                .type(dto.type())
                .description(dto.description())
                .protocol(EquipmentConvertHelper.toProtocolJson(dto.protocol()))
                .image(image)
                .dataModel(dto.dataModel())
                .tenantId(dto.tenantId())
                .build();

        try {
            templateMapper.insert(dao, schema, TPL);
        } catch (DuplicateKeyException e) {
            log.error("创建装备模板失败，唯一键冲突: id={}", id, e);
            return new Result<EquipmentTemplateVO>().error("创建失败，模板名称已存在或 ID 冲突，请重试");
        } catch (DataIntegrityViolationException e) {
            log.error("创建装备模板失败，数据完整性约束违反: {}", e.getMessage(), e);
            return new Result<EquipmentTemplateVO>().error("创建失败，数据完整性约束违反");
        } catch (DataAccessException e) {
            log.error("创建装备模板失败，数据库异常: {}", e.getMessage(), e);
            return new Result<EquipmentTemplateVO>().error("数据库异常，创建失败");
        }

        return new Result<EquipmentTemplateVO>().success(EquipmentConvertHelper.toTemplateVO(dao));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<EquipmentTemplateVO> update(String id, EquipmentTemplateUpdateDTO dto, String userId) {
        // 解析当前用户 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();
        if (schema.isEmpty()) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        // 这里的switch主要是为了日志记录和未来可能的不同处理逻辑预留，目前三种用户类型在实例创建上权限校验逻辑是一致的，都是只能为自己或子账号创建实例
        switch (currentUser.getUserType()) {
            case "PERSONAL", "ENTERPRISE_MAIN" -> {
                // 主账号数据直接定位到Schema即可
                log.info("主账号更新模板, userId={}, schema={}", userId, schema);
            }
            case "ENTERPRISE_SUB" -> {
                // 子账号需要定位到Schema.table
                // 但是table是确定的
                log.info("子账号更新模板, userId={}, schema={}", userId, schema);
            }
            default -> {
                // 如果执行到这里说明我们的系统有大问题！
                log.error("超出预期的行为, 发现未知的用户类型: {}", currentUser.getUserType());
            }
        }

        EquipmentTemplateDAO existing = templateMapper.getById(id, schema, TPL);
        if (existing == null) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TEMPLATE_NOT_FOUND.getMessage());
        }

        // 权限校验
        if (permissionHelper.hasPermission(userId, existing.getTenantId())) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        // 如果修改了名称，检查新名称是否重复
        if (dto.name() != null && !dto.name().equals(existing.getName())) {
            EquipmentTemplateDAO duplicate = templateMapper.getByNameAndTenantId(dto.name(), existing.getTenantId(), schema, TPL);
            if (duplicate != null) {
                return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TEMPLATE_NAME_DUPLICATE.getMessage());
            }
            existing.setName(dto.name());
        }
        if (dto.type() != null) existing.setType(dto.type());
        if (dto.description() != null) existing.setDescription(dto.description());
        if (dto.protocol() != null) existing.setProtocol(EquipmentConvertHelper.toProtocolJson(dto.protocol()));
        if (dto.image() != null) existing.setImage(dto.image());
        if (dto.dataModel() != null) existing.setDataModel(dto.dataModel());

        try {
            templateMapper.update(existing, schema, TPL);
        } catch (DuplicateKeyException e) {
            log.error("更新装备模板失败，唯一键冲突: id={}", id, e);
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TEMPLATE_NAME_DUPLICATE.getMessage());
        } catch (DataAccessException e) {
            log.error("更新装备模板失败，数据库异常: id={}, {}", id, e.getMessage(), e);
            return new Result<EquipmentTemplateVO>().error("数据库异常，更新失败");
        }

        return new Result<EquipmentTemplateVO>().success(helper.toTemplateVOWithCounts(existing, schema));
    }

    @Override
    public Result<EquipmentTemplateVO> getById(String id, String userId) {
        // 解析当前用户 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();
        if (schema.isEmpty()) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        EquipmentTemplateDAO dao = templateMapper.getById(id, schema, TPL);
        if (dao == null) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.TEMPLATE_NOT_FOUND.getMessage());
        }

        // 权限校验
        if (permissionHelper.hasPermission(userId, dao.getTenantId())) {
            return new Result<EquipmentTemplateVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        return new Result<EquipmentTemplateVO>().success(helper.toTemplateVOWithCounts(dao, schema));
    }

    @Override
    public Result<PageResult<EquipmentTemplateVO>> listByTenantId(String tenantId, String userId, Integer page, Integer size) {
        int offset = (page - 1) * size;

        /* 查询权限校验 & 解析 schema */
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<PageResult<EquipmentTemplateVO>>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();

        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<PageResult<EquipmentTemplateVO>>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        // 查询自己的数据，总有权限
        if (userId.equals(tenantId)) {
            if (permissionHelper.isMainAccount(currentUser)) {
                return helper.queryTemplatesByMainAccount(userId, offset, size, page, schema);
            }
            return helper.queryTemplatesSingleTenant(tenantId, offset, size, page, schema);
        }

        // userId != tenantId，说明在查询别人的数据，必须是主账号在查询自己的子账号数据才有权限
        if (permissionHelper.isMainAccount(currentUser)) {
            List<String> subIds = userGrpcClient.getSubUserIdsByUserId(userId).getUserIdsList();
            if (subIds.contains(tenantId)) {
                return helper.queryTemplatesSingleTenant(tenantId, offset, size, page, schema);
            }
        }

        return new Result<PageResult<EquipmentTemplateVO>>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> delete(String id, String userId) {
        // 解析当前用户 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<Void>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();

        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<Void>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        // 这里的switch主要是为了日志记录和未来可能的不同处理逻辑预留，目前三种用户类型在实例创建上权限校验逻辑是一致的，都是只能为自己或子账号创建实例
        switch (currentUser.getUserType()) {
            case "PERSONAL", "ENTERPRISE_MAIN" -> {
                // 主账号数据直接定位到Schema即可
                log.info("主账号删除模板, userId={}, schema={}", userId, schema);
            }
            case "ENTERPRISE_SUB" -> {
                // 子账号需要定位到Schema.table
                // 但是table是确定的
                log.info("子账号删除模板, userId={}, schema={}", userId, schema);
            }
            default -> {
                // 如果执行到这里说明我们的系统有大问题！
                log.error("超出预期的行为, 发现未知的用户类型: {}", currentUser.getUserType());
            }
        }

        EquipmentTemplateDAO dao = templateMapper.getById(id, schema, TPL);
        if (dao == null) {
            return new Result<Void>().error(EquipmentMessageEnum.TEMPLATE_NOT_FOUND.getMessage());
        }

        // 权限校验
        if (permissionHelper.hasPermission(userId, dao.getTenantId())) {
            return new Result<Void>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        try {
            templateMapper.deleteById(id, schema, TPL);
        } catch (DataAccessException e) {
            log.error("删除装备模板失败，数据库异常: id={}, {}", id, e.getMessage(), e);
            return new Result<Void>().error("数据库异常，删除失败");
        }

        return new Result<Void>().success();
    }
}
