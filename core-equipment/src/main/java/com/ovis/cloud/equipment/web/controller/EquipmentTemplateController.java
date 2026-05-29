package com.ovis.cloud.equipment.web.controller;

import com.ovis.cloud.equipment.model.http.dto.EquipmentTemplateCreateDTO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentTemplateUpdateDTO;
import com.ovis.cloud.equipment.model.vo.EquipmentTemplateVO;
import com.ovis.cloud.equipment.service.template.EquipmentTemplateServiceI;
import model.constants.GlobalMessageEnum;
import model.statics.PageResult;
import model.statics.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

@Tag(name = "装备模板管理", description = "装备模板的增删改查接口")
@RestController
@RequestMapping("/equipment/template")
public class EquipmentTemplateController {

    private final EquipmentTemplateServiceI templateService;

    public EquipmentTemplateController(EquipmentTemplateServiceI templateService) {
        this.templateService = templateService;
    }

    @Operation(summary = "创建装备模板")
    @PostMapping("/create")
    public Result<EquipmentTemplateVO> create(@RequestBody EquipmentTemplateCreateDTO dto,
                                              @RequestHeader("X-User-Id") String userId) {
        if (dto.name() == null || dto.tenantId() == null) {
            return new Result<EquipmentTemplateVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        return templateService.create(dto, userId);
    }

    @Operation(summary = "更新装备模板")
    @PutMapping("/update/{id}")
    public Result<EquipmentTemplateVO> update(@PathVariable String id,
                                              @RequestBody EquipmentTemplateUpdateDTO dto,
                                              @RequestHeader("X-User-Id") String userId) {
        return templateService.update(id, dto, userId);
    }

    @Operation(summary = "查询装备模板详情")
    @GetMapping("/{id}")
    public Result<EquipmentTemplateVO> getById(@PathVariable String id,
                                               @RequestHeader("X-User-Id") String userId) {
        return templateService.getById(id, userId);
    }

    @Operation(summary = "分页查询租户下的装备模板")
    @GetMapping("/list")
    public Result<PageResult<EquipmentTemplateVO>> list(
            @RequestParam String tenantId,
            @RequestHeader("X-User-Id") String userId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        return templateService.listByTenantId(tenantId, userId, page, size);
    }

    @Operation(summary = "删除装备模板")
    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable String id,
                               @RequestHeader("X-User-Id") String userId) {
        return templateService.delete(id, userId);
    }
}

