package com.ovis.cloud.equipment.service.instance;

import com.ovis.cloud.equipment.model.http.dto.EquipmentInstanceCreateDTO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentInstanceUpdateDTO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceStatsVO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceVO;
import model.statics.PageResult;
import model.statics.Result;

public interface EquipmentInstanceServiceI {

    Result<EquipmentInstanceVO> create(EquipmentInstanceCreateDTO dto, String userId);

    Result<EquipmentInstanceVO> update(String id, EquipmentInstanceUpdateDTO dto, String userId);

    Result<EquipmentInstanceVO> getById(String id, String userId);

    Result<PageResult<EquipmentInstanceVO>> listByTemplateId(String templateId, String userId, Integer page, Integer size);

    Result<PageResult<EquipmentInstanceVO>> listByTenantId(String tenantId, String userId, Integer page, Integer size);

    Result<Void> delete(String id, String userId);

    Result<EquipmentInstanceStatsVO> getStats(String tenantId, String userId);
}

