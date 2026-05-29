package com.ovis.cloud.equipment.service.instance;

import com.ovis.cloud.equipment.grpc.UserGrpcClient;
import com.ovis.cloud.equipment.mapper.EquipmentInstanceMapper;
import com.ovis.cloud.equipment.mapper.EquipmentTemplateMapper;
import com.ovis.cloud.equipment.model.dao.EquipmentInstanceDAO;
import com.ovis.cloud.equipment.model.dao.EquipmentTemplateDAO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentInstanceCreateDTO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentInstanceUpdateDTO;
import com.ovis.cloud.equipment.model.enums.EquipmentDbEnum;
import com.ovis.cloud.equipment.model.enums.EquipmentMessageEnum;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceStatsVO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceVO;
import com.ovis.cloud.equipment.service.device.DeviceOnlineService;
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
import java.util.Map;
import java.util.UUID;


@Slf4j
@Service
public class EquipmentInstanceServiceE implements EquipmentInstanceServiceI {

    private final EquipmentInstanceMapper instanceMapper;
    private final EquipmentTemplateMapper templateMapper;
    private final UserGrpcClient userGrpcClient;
    private final PermissionHelper permissionHelper;
    private final EquipmentServiceHelper helper;
    private final DeviceOnlineService deviceOnlineService;

    /** 表名常量 */
    private static final String INST = EquipmentDbEnum.INSTANCE_TABLE.getValue();
    private static final String TPL  = EquipmentDbEnum.TEMPLATE_TABLE.getValue();

    /** 默认设备图片（图片上传接口暂无，使用假数据） */
    private static final String DEFAULT_INSTANCE_IMAGE = "https://via.placeholder.com/200x200?text=Device";

    public EquipmentInstanceServiceE(EquipmentInstanceMapper instanceMapper,
                                     EquipmentTemplateMapper templateMapper,
                                     UserGrpcClient userGrpcClient,
                                     PermissionHelper permissionHelper,
                                     EquipmentServiceHelper helper,
                                     DeviceOnlineService deviceOnlineService) {
        this.instanceMapper = instanceMapper;
        this.templateMapper = templateMapper;
        this.userGrpcClient = userGrpcClient;
        this.permissionHelper = permissionHelper;
        this.helper = helper;
        this.deviceOnlineService = deviceOnlineService;
    }

    // ==================== CRUD ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<EquipmentInstanceVO> create(EquipmentInstanceCreateDTO dto, String userId) {
        // 权限校验：只能为自己或子账号创建实例
        if (permissionHelper.hasPermission(userId, dto.tenantId())) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        // 校验租户是否存在
        UserInfoResponse userInfoResponse = userGrpcClient.getUserById(dto.tenantId());
        if (userInfoResponse == null || !userInfoResponse.getSuccess()) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        // 检查付费状态
        if (userInfoResponse.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        String schema = userInfoResponse.getSchemaName();

        // 校验模板是否存在（如果提供了模板ID）
        String templateName = null;
        if (dto.templateId() != null && !dto.templateId().isBlank()) {
            EquipmentTemplateDAO template = templateMapper.getById(dto.templateId(), schema, TPL);
            if (template == null) {
                return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.INSTANCE_BINDTO_TEMPLATE_NOT_FOUND.getMessage());
            }
            templateName = template.getName();
        }

        // 这里的switch主要是为了日志记录和未来可能的不同处理逻辑预留，目前三种用户类型在实例创建上权限校验逻辑是一致的，都是只能为自己或子账号创建实例
        switch (userInfoResponse.getUserType()) {
            case "PERSONAL", "ENTERPRISE_MAIN" -> {
                // 主账号数据直接定位到Schema即可
                log.info("主账号创建实例, tenantId={}, schema={}", dto.tenantId(), schema);
            }
            case "ENTERPRISE_SUB" -> {
                // 子账号需要定位到Schema.table
                // 但是table是确定的
                log.info("子账号创建实例, tenantId={}, schema={}", dto.tenantId(), schema);
            }
            default -> {
                // 如果执行到这里说明我们的系统有大问题！
                log.error("超出预期的行为, 发现未知的用户类型: {}", userInfoResponse.getUserType());
            }
        }

        String id = UUID.randomUUID().toString().replace("-", "");
        String image = (dto.image() != null && !dto.image().isBlank()) ? dto.image() : DEFAULT_INSTANCE_IMAGE;

        EquipmentInstanceDAO dao = EquipmentInstanceDAO.builder()
                .id(id)
                .name(dto.name())
                .templateId(dto.templateId())
                .type(dto.type())
                .description(dto.description())
                .protocol(EquipmentConvertHelper.toProtocolJson(dto.protocol()))
                .image(image)
                .dataModel(dto.dataModel())
                .currentData("{}")
                .location(dto.location())
                .tags(dto.tags())
                .tenantId(dto.tenantId())
                .build();

        try {
            instanceMapper.insert(dao, schema, INST);
        } catch (DuplicateKeyException e) {
            log.error("创建装备实例失败，ID 冲突: {}", id, e);
            return new Result<EquipmentInstanceVO>().error("创建失败，ID 冲突，请重试");
        } catch (DataIntegrityViolationException e) {
            log.error("创建装备实例失败，数据完整性约束违反: {}", e.getMessage(), e);
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.INSTANCE_BINDTO_TEMPLATE_NOT_FOUND.getMessage());
        } catch (DataAccessException e) {
            log.error("创建装备实例失败，数据库异常: {}", e.getMessage(), e);
            return new Result<EquipmentInstanceVO>().error("数据库异常，创建失败");
        }

        return new Result<EquipmentInstanceVO>().success(EquipmentConvertHelper.toInstanceVO(dao, templateName));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<EquipmentInstanceVO> update(String id, EquipmentInstanceUpdateDTO dto, String userId) {
        // 解析当前用户 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();

        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        // 这里的switch主要是为了日志记录和未来可能的不同处理逻辑预留，目前三种用户类型在实例创建上权限校验逻辑是一致的，都是只能为自己或子账号创建实例
        switch (currentUser.getUserType()) {
            case "PERSONAL", "ENTERPRISE_MAIN" -> {
                // 主账号数据直接定位到Schema即可
                log.info("主账号更新实例, userId={}, schema={}", userId, schema);
            }
            case "ENTERPRISE_SUB" -> {
                // 子账号需要定位到Schema.table
                // 但是table是确定的
                log.info("子账号更新实例, userId={}, schema={}", userId, schema);
            }
            default -> {
                // 如果执行到这里说明我们的系统有大问题！
                log.error("超出预期的行为, 发现未知的用户类型: {}", currentUser.getUserType());
            }
        }

        EquipmentInstanceDAO existing = instanceMapper.getById(id, schema, INST);
        if (existing == null) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.INSTANCE_NOT_FOUND.getMessage());
        }

        // 权限校验
        if (permissionHelper.hasPermission(userId, existing.getTenantId())) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        if (dto.name() != null) existing.setName(dto.name());
        if (dto.templateId() != null) existing.setTemplateId(dto.templateId());
        if (dto.type() != null) existing.setType(dto.type());
        if (dto.description() != null) existing.setDescription(dto.description());
        if (dto.protocol() != null) existing.setProtocol(EquipmentConvertHelper.toProtocolJson(dto.protocol()));
        if (dto.image() != null) existing.setImage(dto.image());
        if (dto.dataModel() != null) existing.setDataModel(dto.dataModel());
        if (dto.location() != null) existing.setLocation(dto.location());
        if (dto.tags() != null) existing.setTags(dto.tags());

        // 如果修改了模板ID，校验模板是否存在
        if (dto.templateId() != null && !dto.templateId().isBlank()) {
            EquipmentTemplateDAO template = templateMapper.getById(dto.templateId(), schema, TPL);
            if (template == null) {
                return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.INSTANCE_BINDTO_TEMPLATE_NOT_FOUND.getMessage());
            }
        }

        try {
            instanceMapper.update(existing, schema, INST);
        } catch (DataIntegrityViolationException e) {
            log.error("更新装备实例失败，数据完整性约束违反: id={}, {}", id, e.getMessage(), e);
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.INSTANCE_BINDTO_TEMPLATE_NOT_FOUND.getMessage());
        } catch (DataAccessException e) {
            log.error("更新装备实例失败，数据库异常: id={}, {}", id, e.getMessage(), e);
            return new Result<EquipmentInstanceVO>().error("数据库异常，更新失败");
        }

        String templateName = helper.resolveTemplateName(existing.getTemplateId(), schema);
        return new Result<EquipmentInstanceVO>().success(EquipmentConvertHelper.toInstanceVO(existing, templateName));
    }

    @Override
    public Result<EquipmentInstanceVO> getById(String id, String userId) {
        // 解析当前用户 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();

        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        EquipmentInstanceDAO dao = instanceMapper.getById(id, schema, INST);
        if (dao == null) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.INSTANCE_NOT_FOUND.getMessage());
        }

        // 权限校验
        if (permissionHelper.hasPermission(userId, dao.getTenantId())) {
            return new Result<EquipmentInstanceVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        String templateName = helper.resolveTemplateName(dao.getTemplateId(), schema);
        EquipmentInstanceVO vo = EquipmentConvertHelper.toInstanceVO(dao, templateName);
        // 从 Redis 读取实时在线状态（以实例 id 作为 deviceId）
        vo.setOnline(deviceOnlineService.isOnline(dao.getId()));
        // 从 Redis 综合判定设备状态（online / offline / warning / error）
        vo.setStatus(deviceOnlineService.resolveFullStatus(dao.getId()));
        // 从 Redis 读取摄像头通道列表
        vo.setMediaCameraChannels(deviceOnlineService.getCameraChannels(dao.getId()));
        return new Result<EquipmentInstanceVO>().success(vo);
    }

    @Override
    public Result<PageResult<EquipmentInstanceVO>> listByTemplateId(String templateId, String userId, Integer page, Integer size) {
        int offset = (page - 1) * size;

        // 解析当前用户 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<PageResult<EquipmentInstanceVO>>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();

        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<PageResult<EquipmentInstanceVO>>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        // 获取模板信息并校验权限
        EquipmentTemplateDAO template = templateMapper.getById(templateId, schema, TPL);
        if (template == null) {
            return new Result<PageResult<EquipmentInstanceVO>>().error(EquipmentMessageEnum.INSTANCE_BINDTO_TEMPLATE_NOT_FOUND.getMessage());
        }
        if (permissionHelper.hasPermission(userId, template.getTenantId())) {
            return new Result<PageResult<EquipmentInstanceVO>>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        List<EquipmentInstanceDAO> records = instanceMapper.listByTemplateId(templateId, offset, size, schema, INST);
        Long total = instanceMapper.countByTemplateId(templateId, schema, INST);
        String templateName = template.getName();

        // 批量查 Redis：在线状态 + 告警/错误状态 + 摄像头通道（以实例 id 作为 deviceId）
        List<String> deviceIds = records.stream().map(EquipmentInstanceDAO::getId).toList();
        Map<String, Boolean> onlineMap = deviceOnlineService.batchIsOnline(deviceIds);
        Map<String, String> statusMap = deviceOnlineService.batchGetDeviceStatus(deviceIds);
        Map<String, List<String>> cameraMap = deviceOnlineService.batchGetCameraChannels(deviceIds);

        List<EquipmentInstanceVO> voList = records.stream()
                .map(dao -> {
                    EquipmentInstanceVO vo = EquipmentConvertHelper.toInstanceVO(dao, templateName);
                    boolean online = onlineMap.getOrDefault(dao.getId(), false);
                    vo.setOnline(online);
                    String alertStatus = statusMap.get(dao.getId());
                    if ("error".equals(alertStatus)) {
                        vo.setStatus("error");
                    } else if ("warning".equals(alertStatus)) {
                        vo.setStatus("warning");
                    } else {
                        vo.setStatus(online ? "online" : "offline");
                    }
                    vo.setMediaCameraChannels(cameraMap.getOrDefault(dao.getId(), List.of()));
                    return vo;
                })
                .toList();
        return new Result<PageResult<EquipmentInstanceVO>>().success(PageResult.of(voList, total, page, size));
    }

    @Override
    public Result<PageResult<EquipmentInstanceVO>> listByTenantId(String tenantId, String userId, Integer page, Integer size) {
        int offset = (page - 1) * size;

        // 查询当前登录用户信息 & 解析 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<PageResult<EquipmentInstanceVO>>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();

        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<PageResult<EquipmentInstanceVO>>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        // 当前用户就是要查询的租户 —— 直接放行
        if (userId.equals(tenantId)) {
            if (permissionHelper.isMainAccount(currentUser)) {
                return helper.queryInstancesByMainAccount(userId, offset, size, page, schema);
            }
            return helper.queryInstancesSingleTenant(tenantId, offset, size, page, schema);
        }

        // 当前用户和要查询的租户不一致 —— 需要校验权限
        if (permissionHelper.isMainAccount(currentUser)) {
            List<String> subIds = userGrpcClient.getSubUserIdsByUserId(userId).getUserIdsList();
            if (subIds.contains(tenantId)) {
                return helper.queryInstancesSingleTenant(tenantId, offset, size, page, schema);
            }
        }

        return new Result<PageResult<EquipmentInstanceVO>>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
    }

    @Override
    public Result<EquipmentInstanceStatsVO> getStats(String tenantId, String userId) {
        // 查询当前登录用户信息 & 解析 schema
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) {
            return new Result<EquipmentInstanceStatsVO>().error(EquipmentMessageEnum.TENANT_NOT_FOUND.getMessage());
        }
        String schema = currentUser.getSchemaName();

        // 检查付费状态
        if (currentUser.getPaymentStatus().equals(model.enums.PaymentEnum.UN_PAYED.getPaymentType())) {
            return new Result<EquipmentInstanceStatsVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }

        // 当前用户就是要查询的租户
        if (userId.equals(tenantId)) {
            if (permissionHelper.isMainAccount(currentUser)) {
                return helper.buildStatsForMainAccount(userId, schema);
            }
            return helper.buildStatsForSingleTenant(tenantId, schema);
        }

        // 主账号查子账号的统计
        if (permissionHelper.isMainAccount(currentUser)) {
            List<String> subIds = userGrpcClient.getSubUserIdsByUserId(userId).getUserIdsList();
            if (subIds.contains(tenantId)) {
                return helper.buildStatsForSingleTenant(tenantId, schema);
            }
        }

        return new Result<EquipmentInstanceStatsVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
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
                log.info("主账号删除实例, userId={}, schema={}", userId, schema);
            }
            case "ENTERPRISE_SUB" -> {
                // 子账号需要定位到Schema.table
                // 但是table是确定的
                log.info("子账号删除实例, userId={}, schema={}", userId, schema);
            }
            default -> {
                // 如果执行到这里说明我们的系统有大问题！
                log.error("超出预期的行为, 发现未知的用户类型: {}", currentUser.getUserType());
            }
        }

        EquipmentInstanceDAO dao = instanceMapper.getById(id, schema, INST);
        if (dao == null) {
            return new Result<Void>().error(EquipmentMessageEnum.INSTANCE_NOT_FOUND.getMessage());
        }

        // 权限校验
        if (permissionHelper.hasPermission(userId, dao.getTenantId())) {
            return new Result<Void>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }

        try {
            instanceMapper.deleteById(id, schema, INST);
        } catch (DataAccessException e) {
            log.error("删除装备实例失败，数据库异常: id={}, {}", id, e.getMessage(), e);
            return new Result<Void>().error("数据库异常，删除失败");
        }
        return new Result<Void>().success();
    }
}
