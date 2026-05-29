package com.ovis.cloud.equipment.service.template;

import com.ovis.cloud.equipment.model.http.dto.EquipmentTemplateCreateDTO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentTemplateUpdateDTO;
import com.ovis.cloud.equipment.model.vo.EquipmentTemplateVO;
import model.statics.PageResult;
import model.statics.Result;

public interface EquipmentTemplateServiceI {

    Result<EquipmentTemplateVO> create(EquipmentTemplateCreateDTO dto, String userId);

    Result<EquipmentTemplateVO> update(String id, EquipmentTemplateUpdateDTO dto, String userId);

    Result<EquipmentTemplateVO> getById(String id, String userId);

    Result<PageResult<EquipmentTemplateVO>> listByTenantId(String tenantId, String userId, Integer page, Integer size);

    Result<Void> delete(String id, String userId);
}

