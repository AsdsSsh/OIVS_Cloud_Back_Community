package com.ovis.cloud.equipment.web.controller;

import com.ovis.cloud.equipment.model.http.dto.EquipmentInstanceCreateDTO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentInstanceUpdateDTO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceStatsVO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceVO;
import com.ovis.cloud.equipment.service.device.DeviceOnlineService;
import com.ovis.cloud.equipment.service.instance.EquipmentInstanceServiceI;
import model.constants.GlobalMessageEnum;
import model.statics.PageResult;
import model.statics.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@Tag(name = "装备实例管理", description = "装备实例的增删改查及状态管理接口")
@RestController
@RequestMapping("/equipment/instance")
public class EquipmentInstanceController {

    private final EquipmentInstanceServiceI instanceService;
    private final DeviceOnlineService deviceOnlineService;
    private final StringRedisTemplate redisTemplate;

    public EquipmentInstanceController(EquipmentInstanceServiceI instanceService,
                                       DeviceOnlineService deviceOnlineService,
                                       StringRedisTemplate redisTemplate) {
        this.instanceService = instanceService;
        this.deviceOnlineService = deviceOnlineService;
        this.redisTemplate = redisTemplate;
    }

    @Operation(summary = "创建装备实例")
    @PostMapping("/create")
    public Result<EquipmentInstanceVO> create(@RequestBody EquipmentInstanceCreateDTO dto,
                                              @RequestHeader("X-User-Id") String userId) {
        if (dto.name() == null || dto.tenantId() == null) {
            return new Result<EquipmentInstanceVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return instanceService.create(dto, userId);
    }

    @Operation(summary = "更新装备实例")
    @PutMapping("/update/{id}")
    public Result<EquipmentInstanceVO> update(@PathVariable String id,
                                              @RequestBody EquipmentInstanceUpdateDTO dto,
                                              @RequestHeader("X-User-Id") String userId) {
        return instanceService.update(id, dto, userId);
    }

    @Operation(summary = "查询装备实例详情")
    @GetMapping("/{id}")
    public Result<EquipmentInstanceVO> getById(@PathVariable String id,
                                               @RequestHeader("X-User-Id") String userId) {
        return instanceService.getById(id, userId);
    }

    @Operation(summary = "分页查询模板下的装备实例")
    @GetMapping("/list/by-template")
    public Result<PageResult<EquipmentInstanceVO>> listByTemplate(
            @RequestParam String templateId,
            @RequestHeader("X-User-Id") String userId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        return instanceService.listByTemplateId(templateId, userId, page, size);
    }

    @Operation(summary = "分页查询租户下的装备实例")
    @GetMapping("/list/by-tenant")
    public Result<PageResult<EquipmentInstanceVO>> listByTenant(
            @RequestParam String tenantId,
            @RequestHeader("X-User-Id") String userId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        return instanceService.listByTenantId(tenantId, userId, page, size);
    }

    @Operation(summary = "查询装备实例统计信息", description = "返回设备总数、在线/离线/告警/错误数量及今日新增")
    @GetMapping("/stats")
    public Result<EquipmentInstanceStatsVO> getStats(
            @RequestParam String tenantId,
            @RequestHeader("X-User-Id") String userId) {
        return instanceService.getStats(tenantId, userId);
    }

    @Operation(summary = "删除装备实例")
    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable String id,
                               @RequestHeader("X-User-Id") String userId) {
        return instanceService.delete(id, userId);
    }

    /**
     * 【临时调试接口】直接检测 Redis 中 device:online:{deviceId} 的状态
     * 调用示例: GET /equipment/instance/debug/online?deviceId=device_001
     * 排查完成后请删除此接口
     */
    @Operation(summary = "[DEBUG] 直接查 Redis 在线状态")
    @GetMapping("/debug/online")
    public Map<String, Object> debugOnline(@RequestParam String deviceId) {
        Map<String, Object> info = new LinkedHashMap<>();
        String key = "device:online:" + deviceId;

        // 1. 通过 DeviceOnlineService 查（走业务逻辑）
        boolean serviceResult = deviceOnlineService.isOnline(deviceId);

        // 2. 直接用 StringRedisTemplate 查（跳过业务逻辑）
        Boolean hasKey = redisTemplate.hasKey(key);
        String value = redisTemplate.opsForValue().get(key);

        // 3. 检查 RedisTemplate 连接的实际 database
        Object connFactory = redisTemplate.getConnectionFactory();

        info.put("deviceId", deviceId);
        info.put("redisKey", key);
        info.put("DeviceOnlineService.isOnline()", serviceResult);
        info.put("redisTemplate.hasKey()", hasKey);
        info.put("redisTemplate.get()", value);
        info.put("connectionFactory", connFactory != null ? connFactory.toString() : "null");

        return info;
    }
}

