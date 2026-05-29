package com.ovis.cloud.equipment.web.controller;

import com.ovis.cloud.equipment.model.http.dto.KeyMappingUpdateDTO;
import com.ovis.cloud.equipment.model.vo.KeyMappingVO;
import com.ovis.cloud.equipment.model.vo.KeyPresetVO;
import com.ovis.cloud.equipment.service.keymapping.KeyMappingServiceI;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import model.statics.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 键位映射管理 REST 接口（每设备独立、回退到租户级映射或全局默认预设）。
 * <p>
 * <b>路由设计：</b>
 * <ul>
 *   <li>GET  /equipment/key-mapping/effective    获取生效映射（缓存 → 设备 → 租户回退 → 默认预设）</li>
 *   <li>PUT  /equipment/key-mapping              整包更新设备映射（乐观锁）</li>
 *   <li>POST /equipment/key-mapping/reset        删除设备自定义，回退默认预设</li>
 *   <li>GET  /equipment/key-mapping/presets      列出全局默认预设</li>
 * </ul>
 */
@Tag(name = "键位映射管理", description = "设备级键位映射的查询与修改（基于默认预设，可整包覆盖）")
@RestController
@RequestMapping("/equipment/key-mapping")
public class KeyMappingController {

    private final KeyMappingServiceI keyMappingService;

    public KeyMappingController(KeyMappingServiceI keyMappingService) {
        this.keyMappingService = keyMappingService;
    }

    @Operation(summary = "获取设备当前生效的键位映射",
            description = "查询顺序：Redis 缓存 → 设备自定义 → 租户级回退 → 全局默认预设")
    @GetMapping("/effective")
    public Result<KeyMappingVO> getEffective(@RequestParam String tenantId,
                                             @RequestParam String deviceId,
                                             @RequestParam(defaultValue = "v2") String protocolVersion,
                                             @RequestHeader("X-User-Id") String userId) {
        return keyMappingService.getEffective(tenantId, deviceId, protocolVersion, userId);
    }

    @Operation(summary = "整包更新设备键位映射",
            description = "首次写入 version 传 0；后续更新需带上读接口返回的 version 做乐观锁。deviceId 必填且必须属于该 tenantId。")
    @PutMapping
    public Result<KeyMappingVO> upsert(@RequestBody KeyMappingUpdateDTO dto,
                                       @RequestHeader("X-User-Id") String userId) {
        return keyMappingService.upsert(dto, userId);
    }

    @Operation(summary = "重置设备键位映射为默认预设")
    @PostMapping("/reset")
    public Result<Void> reset(@RequestParam String tenantId,
                              @RequestParam String deviceId,
                              @RequestParam(defaultValue = "v2") String protocolVersion,
                              @RequestHeader("X-User-Id") String userId) {
        return keyMappingService.reset(tenantId, deviceId, protocolVersion, userId);
    }

    @Operation(summary = "列出全局默认预设", description = "可按 protocolVersion 过滤")
    @GetMapping("/presets")
    public Result<List<KeyPresetVO>> listPresets(@RequestParam(required = false) String protocolVersion) {
        return keyMappingService.listPresets(protocolVersion);
    }
}
