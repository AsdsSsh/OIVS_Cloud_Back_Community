package com.ovis.cloud.equipment.service.keymapping;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovis.cloud.equipment.grpc.UserGrpcClient;
import com.ovis.cloud.equipment.mapper.EquipmentInstanceMapper;
import com.ovis.cloud.equipment.mapper.KeyMappingMapper;
import com.ovis.cloud.equipment.mapper.KeyPresetMapper;
import com.ovis.cloud.equipment.model.dao.EquipmentInstanceDAO;
import com.ovis.cloud.equipment.model.dao.KeyMappingDAO;
import com.ovis.cloud.equipment.model.dao.KeyPresetDAO;
import com.ovis.cloud.equipment.model.enums.EquipmentDbEnum;
import com.ovis.cloud.equipment.model.enums.EquipmentMessageEnum;
import com.ovis.cloud.equipment.model.http.dto.KeyMappingUpdateDTO;
import com.ovis.cloud.equipment.model.vo.KeyMappingVO;
import com.ovis.cloud.equipment.model.vo.KeyPresetVO;
import com.ovis.cloud.equipment.tools.PermissionHelper;
import com.ovis.cloud.grpc.user.UserInfoResponse;
import lombok.extern.slf4j.Slf4j;
import model.statics.Result;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 键位映射服务（方案 C：PostgreSQL 权威 + Redis 缓存）。
 * <p>
 * 主维度：设备（deviceId）+ 协议版本。
 * 读路径：Redis 缓存 → 设备自定义 → 租户级回退（历史兼容） → 全局默认预设。<br>
 * 写路径：DB 乐观锁 UPSERT → 失效 Redis 缓存。
 */
@Slf4j
@Service
public class KeyMappingServiceE implements KeyMappingServiceI {

    /** 键位映射表名（位于租户 Schema 下） */
    public static final String KEY_MAPPING_TABLE = "control_key_mapping";

    /** 装备实例表名（用于 deviceId 校验） */
    private static final String INSTANCE_TABLE = EquipmentDbEnum.INSTANCE_TABLE.getValue();

    /** 当前支持的协议版本枚举 */
    private static final Set<String> SUPPORTED_PROTOCOLS = Set.of("v1", "v2");

    /** source 取值 */
    private static final String SOURCE_DEVICE = "device";
    private static final String SOURCE_TENANT = "tenant";
    private static final String SOURCE_PRESET = "preset";

    private final KeyMappingMapper keyMappingMapper;
    private final KeyPresetMapper keyPresetMapper;
    private final EquipmentInstanceMapper equipmentInstanceMapper;
    private final KeyMappingCacheRepository cacheRepository;
    private final UserGrpcClient userGrpcClient;
    private final PermissionHelper permissionHelper;
    private final ObjectMapper objectMapper;

    public KeyMappingServiceE(KeyMappingMapper keyMappingMapper,
                              KeyPresetMapper keyPresetMapper,
                              EquipmentInstanceMapper equipmentInstanceMapper,
                              KeyMappingCacheRepository cacheRepository,
                              UserGrpcClient userGrpcClient,
                              PermissionHelper permissionHelper,
                              ObjectMapper objectMapper) {
        this.keyMappingMapper = keyMappingMapper;
        this.keyPresetMapper = keyPresetMapper;
        this.equipmentInstanceMapper = equipmentInstanceMapper;
        this.cacheRepository = cacheRepository;
        this.userGrpcClient = userGrpcClient;
        this.permissionHelper = permissionHelper;
        this.objectMapper = objectMapper;
    }

    // ==================== 读 ====================

    @Override
    public Result<KeyMappingVO> getEffective(String tenantId, String deviceId, String protocolVersion, String userId) {
        Result<KeyMappingVO> permErr = checkParamAndPermission(tenantId, deviceId, protocolVersion, userId);
        if (permErr != null) return permErr;

        // 1. Redis 缓存（设备维度）
        KeyMappingVO cached = cacheRepository.getDevice(tenantId, deviceId, protocolVersion);
        if (cached != null) {
            log.debug("[KeyMapping] 缓存命中，tenantId={}, deviceId={}, protocol={}",
                    tenantId, deviceId, protocolVersion);
            return new Result<KeyMappingVO>().success(cached);
        }

        // 2. 解析租户 Schema
        String schema = resolveSchema(userId);
        if (schema == null) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        ensureSchemaTable(schema);

        // 3. 设备存在性校验（必须归属当前 tenantId）
        Result<KeyMappingVO> deviceErr = checkDeviceExists(deviceId, tenantId, schema);
        if (deviceErr != null) return deviceErr;

        // 4. 设备自定义
        KeyMappingDAO deviceDao = keyMappingMapper.getByDeviceAndProtocol(
                deviceId, protocolVersion, schema, KEY_MAPPING_TABLE);
        if (deviceDao != null) {
            KeyMappingVO vo = toVOFromDao(deviceDao, SOURCE_DEVICE, deviceId);
            cacheRepository.putDevice(vo);
            return new Result<KeyMappingVO>().success(vo);
        }

        // 5. 租户级回退（历史兼容：device_id IS NULL 的记录）
        KeyMappingDAO tenantDao = keyMappingMapper.getLegacyTenantFallback(
                tenantId, protocolVersion, schema, KEY_MAPPING_TABLE);
        if (tenantDao != null) {
            KeyMappingVO vo = toVOFromDao(tenantDao, SOURCE_TENANT, deviceId);
            cacheRepository.putDevice(vo);
            return new Result<KeyMappingVO>().success(vo);
        }

        // 6. 全局默认预设回退
        KeyPresetDAO preset = keyPresetMapper.getDefaultByProtocol(protocolVersion);
        if (preset == null) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_PRESET_NOT_FOUND.getMessage());
        }
        KeyMappingVO vo = KeyMappingVO.builder()
                .tenantId(tenantId)
                .deviceId(deviceId)
                .protocolVersion(protocolVersion)
                .presetId(preset.getId())
                .source(SOURCE_PRESET)
                .mapping(parseJsonObject(preset.getMapping()))
                .version(0L)
                .build();
        cacheRepository.putDevice(vo);
        return new Result<KeyMappingVO>().success(vo);
    }

    // ==================== 写 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<KeyMappingVO> upsert(KeyMappingUpdateDTO dto, String userId) {
        if (dto == null || dto.tenantId() == null || dto.deviceId() == null
                || dto.protocolVersion() == null || dto.mapping() == null) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_INVALID.getMessage());
        }
        Result<KeyMappingVO> permErr = checkParamAndPermission(
                dto.tenantId(), dto.deviceId(), dto.protocolVersion(), userId);
        if (permErr != null) return permErr;

        // 严格校验：拒绝旧结构 + schemaVersion/protocolVersion + functionMap 必填 + 按键不可重复
        // 同时对 functionMap 做归一化：缺失的 key 字段统一补成 ""
        Result<KeyMappingVO> mappingErr = validateMapping(dto.mapping(), dto.protocolVersion());
        if (mappingErr != null) return mappingErr;

        String schema = resolveSchema(userId);
        if (schema == null) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        ensureSchemaTable(schema);

        // 设备存在性校验
        Result<KeyMappingVO> deviceErr = checkDeviceExists(dto.deviceId(), dto.tenantId(), schema);
        if (deviceErr != null) return deviceErr;

        String mappingJson;
        try {
            mappingJson = objectMapper.writeValueAsString(dto.mapping());
        } catch (JsonProcessingException e) {
            log.warn("[KeyMapping] mapping 序列化失败，userId={}, err={}", userId, e.getMessage());
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_INVALID.getMessage());
        }

        KeyMappingDAO existing = keyMappingMapper.getByDeviceAndProtocol(
                dto.deviceId(), dto.protocolVersion(), schema, KEY_MAPPING_TABLE);

        try {
            if (existing == null) {
                // 首次写入：必须 version 为空或 0
                if (dto.version() != null && dto.version() > 0) {
                    return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_VERSION_CONFLICT.getMessage());
                }
                KeyMappingDAO dao = KeyMappingDAO.builder()
                        .id(UUID.randomUUID().toString().replace("-", ""))
                        .tenantId(dto.tenantId())
                        .deviceId(dto.deviceId())
                        .protocolVersion(dto.protocolVersion())
                        .presetId(dto.presetId())
                        .mapping(mappingJson)
                        .version(0L)
                        .updatedBy(userId)
                        .build();
                keyMappingMapper.insert(dao, schema, KEY_MAPPING_TABLE);
            } else {
                long expectedVersion = dto.version() == null ? existing.getVersion() : dto.version();
                KeyMappingDAO dao = KeyMappingDAO.builder()
                        .tenantId(dto.tenantId())
                        .deviceId(dto.deviceId())
                        .protocolVersion(dto.protocolVersion())
                        .presetId(dto.presetId())
                        .mapping(mappingJson)
                        .updatedBy(userId)
                        .build();
                int affected = keyMappingMapper.updateDeviceWithVersion(
                        dao, expectedVersion, schema, KEY_MAPPING_TABLE);
                if (affected == 0) {
                    return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_VERSION_CONFLICT.getMessage());
                }
            }
        } catch (DataAccessException e) {
            log.error("[KeyMapping] 写入失败，tenantId={}, deviceId={}, protocol={}",
                    dto.tenantId(), dto.deviceId(), dto.protocolVersion(), e);
            return new Result<KeyMappingVO>().error("数据库异常，更新失败");
        }

        // 失效缓存
        cacheRepository.evictDevice(dto.tenantId(), dto.deviceId(), dto.protocolVersion());

        // 直接返回最新视图（再读一次保证一致）
        KeyMappingDAO latest = keyMappingMapper.getByDeviceAndProtocol(
                dto.deviceId(), dto.protocolVersion(), schema, KEY_MAPPING_TABLE);
        KeyMappingVO vo = toVOFromDao(latest, SOURCE_DEVICE, dto.deviceId());
        cacheRepository.putDevice(vo);
        return new Result<KeyMappingVO>().success(vo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> reset(String tenantId, String deviceId, String protocolVersion, String userId) {
        Result<KeyMappingVO> permErr = checkParamAndPermission(tenantId, deviceId, protocolVersion, userId);
        if (permErr != null) {
            return new Result<Void>().error(permErr.getDescription());
        }
        String schema = resolveSchema(userId);
        if (schema == null) {
            return new Result<Void>().error(EquipmentMessageEnum.TENANT_SCHEMA_NOT_FOUND.getMessage());
        }
        ensureSchemaTable(schema);

        Result<KeyMappingVO> deviceErr = checkDeviceExists(deviceId, tenantId, schema);
        if (deviceErr != null) {
            return new Result<Void>().error(deviceErr.getDescription());
        }

        try {
            keyMappingMapper.deleteByDeviceAndProtocol(deviceId, protocolVersion, schema, KEY_MAPPING_TABLE);
        } catch (DataAccessException e) {
            log.error("[KeyMapping] 重置失败，tenantId={}, deviceId={}, protocol={}",
                    tenantId, deviceId, protocolVersion, e);
            return new Result<Void>().error("数据库异常，重置失败");
        }
        cacheRepository.evictDevice(tenantId, deviceId, protocolVersion);
        return new Result<Void>().success();
    }

    @Override
    public Result<List<KeyPresetVO>> listPresets(String protocolVersion) {
        if (protocolVersion != null && !SUPPORTED_PROTOCOLS.contains(protocolVersion)) {
            return new Result<List<KeyPresetVO>>().error(EquipmentMessageEnum.KEY_MAPPING_INVALID.getMessage());
        }
        List<KeyPresetDAO> rows = keyPresetMapper.list(protocolVersion);
        List<KeyPresetVO> vos = new ArrayList<>(rows.size());
        for (KeyPresetDAO d : rows) {
            vos.add(KeyPresetVO.builder()
                    .id(d.getId())
                    .name(d.getName())
                    .protocolVersion(d.getProtocolVersion())
                    .description(d.getDescription())
                    .isDefault(d.getIsDefault())
                    .mapping(parseJsonObject(d.getMapping()))
                    .createdAt(d.getCreatedAt())
                    .updatedAt(d.getUpdatedAt())
                    .build());
        }
        return new Result<List<KeyPresetVO>>().success(vos);
    }

    // ==================== 私有工具 ====================

    private Result<KeyMappingVO> checkParamAndPermission(String tenantId, String deviceId,
                                                         String protocolVersion, String userId) {
        if (tenantId == null || tenantId.isBlank()
                || deviceId == null || deviceId.isBlank()
                || protocolVersion == null || !SUPPORTED_PROTOCOLS.contains(protocolVersion)) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_INVALID.getMessage());
        }
        if (permissionHelper.hasPermission(userId, tenantId)) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.PERMISSION_DENIED.getMessage());
        }
        return null;
    }

    /** 校验 deviceId 在当前 schema 下存在且归属 tenantId */
    private Result<KeyMappingVO> checkDeviceExists(String deviceId, String tenantId, String schema) {
        EquipmentInstanceDAO instance;
        try {
            instance = equipmentInstanceMapper.getById(deviceId, schema, INSTANCE_TABLE);
        } catch (DataAccessException e) {
            log.warn("[KeyMapping] 校验 deviceId 失败，schema={}, deviceId={}, err={}",
                    schema, deviceId, e.getMessage());
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.DEVICE_NOT_FOUND.getMessage());
        }
        if (instance == null) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.DEVICE_NOT_FOUND.getMessage());
        }
        if (instance.getTenantId() == null || !instance.getTenantId().equals(tenantId)) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.DEVICE_NOT_FOUND.getMessage());
        }
        return null;
    }

    /** 通过 gRPC 解析当前请求用户的 schemaName，所有租户键位映射表都落在该 Schema 下。 */
    private String resolveSchema(String userId) {
        UserInfoResponse currentUser = userGrpcClient.getUserById(userId);
        if (currentUser == null || !currentUser.getSuccess()) return null;
        String schema = currentUser.getSchemaName();
        if (schema == null || schema.isEmpty()) return null;
        if (model.enums.PaymentEnum.UN_PAYED.getPaymentType().equals(currentUser.getPaymentStatus())) {
            return null;
        }
        return schema;
    }

    /** 兜底建表 + 兜底加列 + 兜底建索引，保证存量租户也能直接使用键位映射接口。 */
    private void ensureSchemaTable(String schema) {
        try {
            keyMappingMapper.ensureTable(schema, KEY_MAPPING_TABLE);
            keyMappingMapper.ensureDeviceIdColumn(schema, KEY_MAPPING_TABLE);
            keyMappingMapper.dropLegacyTenantUnique(schema, KEY_MAPPING_TABLE);
            keyMappingMapper.ensureDeviceUniqueIndex(schema, KEY_MAPPING_TABLE);
            keyMappingMapper.ensureTenantLegacyUniqueIndex(schema, KEY_MAPPING_TABLE);
        } catch (DataAccessException e) {
            // 不阻断业务：极少数情况下并发建表/建索引会触发异常，下次重试即可
            log.debug("[KeyMapping] ensureTable 异常忽略，schema={}, err={}", schema, e.getMessage());
        }
    }

    private KeyMappingVO toVOFromDao(KeyMappingDAO dao, String source, String requestDeviceId) {
        return KeyMappingVO.builder()
                .tenantId(dao.getTenantId())
                // 命中 tenant 回退时 dao.deviceId 为 null，回显请求 deviceId 便于前端展示
                .deviceId(dao.getDeviceId() != null ? dao.getDeviceId() : requestDeviceId)
                .protocolVersion(dao.getProtocolVersion())
                .presetId(dao.getPresetId())
                .source(source)
                .mapping(parseJsonObject(dao.getMapping()))
                .version(dao.getVersion())
                .updatedBy(dao.getUpdatedBy())
                .createdAt(dao.getCreatedAt())
                .updatedAt(dao.getUpdatedAt())
                .build();
    }

    private Map<String, Object> parseJsonObject(String json) {
        if (json == null || json.isBlank()) return Collections.emptyMap();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (JsonProcessingException e) {
            log.warn("[KeyMapping] mapping JSON 解析失败：{}", e.getMessage());
            return Collections.emptyMap();
        }
    }

    /**
     * 校验并归一化 mapping 结构（schemaVersion 2.0 严格模式）。
     * <ul>
     *   <li>拒绝顶层包含已废弃字段 {@code keyMap}（旧结构）；</li>
     *   <li>{@code mapping.schemaVersion} 必须等于 {@code "2.0"}；</li>
     *   <li>{@code mapping.protocolVersion} 如存在，必须与 DTO 的 protocolVersion 一致；
     *       不存在时由服务端补齐为 DTO 的 protocolVersion；</li>
     *   <li>必须包含顶级对象字段 {@code functionMap}（Map&lt;String,Object&gt;）；</li>
     *   <li>每个功能 entry 必须为对象，{@code key} 字段必须为字符串（允许 ""）；
     *       缺失 {@code key} 字段时归一化为 ""（写库时一并落库）；</li>
     *   <li>所有非空 {@code key} 不可重复（同一按键不可绑定多个功能）。</li>
     * </ul>
     * 校验失败返回带错误码的 Result；通过返回 null（mapping 可能被原地修改以完成归一化）。
     */
    @SuppressWarnings("unchecked")
    Result<KeyMappingVO> validateMapping(Map<String, Object> mapping, String dtoProtocolVersion) {
        if (mapping == null) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_FUNCTION_MAP_REQUIRED.getMessage());
        }
        // 1) 拒绝旧结构
        if (mapping.containsKey("keyMap")) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_LEGACY_REJECTED.getMessage());
        }
        // 2) schemaVersion 严格校验
        Object schemaVer = mapping.get("schemaVersion");
        if (!(schemaVer instanceof String) || !"2.0".equals(schemaVer)) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_SCHEMA_VERSION_INVALID.getMessage());
        }
        // 3) protocolVersion 一致性：存在则必须匹配；不存在则补齐
        Object pv = mapping.get("protocolVersion");
        if (pv != null) {
            if (!(pv instanceof String) || !pv.equals(dtoProtocolVersion)) {
                return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_PROTOCOL_MISMATCH.getMessage());
            }
        } else {
            mapping.put("protocolVersion", dtoProtocolVersion);
        }
        // 4) functionMap 必填
        Object fmObj = mapping.get("functionMap");
        if (!(fmObj instanceof Map)) {
            return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_FUNCTION_MAP_REQUIRED.getMessage());
        }
        Map<String, Object> functionMap = (Map<String, Object>) fmObj;

        Set<String> seenKeys = new HashSet<>();
        for (Map.Entry<String, Object> entry : functionMap.entrySet()) {
            Object v = entry.getValue();
            if (!(v instanceof Map)) {
                return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_FUNCTION_MAP_REQUIRED.getMessage());
            }
            Map<String, Object> fnEntry = (Map<String, Object>) v;
            Object keyVal = fnEntry.get("key");
            if (keyVal != null && !(keyVal instanceof String)) {
                return new Result<KeyMappingVO>().error(EquipmentMessageEnum.KEY_MAPPING_INVALID.getMessage());
            }
            // 归一化：缺失或 null -> 写回 ""，确保数据库契约一致
            String keyStr = keyVal == null ? "" : (String) keyVal;
            fnEntry.put("key", keyStr);
            if (keyStr.isEmpty()) continue; // 未设置按键不参与去重
            if (!seenKeys.add(keyStr)) {
                log.warn("[KeyMapping] 检测到重复按键: {}（功能: {}）", keyStr, entry.getKey());
                return new Result<KeyMappingVO>().error(
                        EquipmentMessageEnum.KEY_MAPPING_DUPLICATE_KEY.getMessage() + "（按键: " + keyStr + "）");
            }
        }
        return null;
    }
}

