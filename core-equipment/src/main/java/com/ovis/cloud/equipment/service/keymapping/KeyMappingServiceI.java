package com.ovis.cloud.equipment.service.keymapping;

import com.ovis.cloud.equipment.model.http.dto.KeyMappingUpdateDTO;
import com.ovis.cloud.equipment.model.vo.KeyMappingVO;
import com.ovis.cloud.equipment.model.vo.KeyPresetVO;
import model.statics.Result;

import java.util.List;

public interface KeyMappingServiceI {

    /**
     * 获取设备在指定协议版本下的有效键位映射。
     * 顺序：Redis 缓存 → 设备自定义 → 租户级回退（历史兼容） → 全局默认预设。
     */
    Result<KeyMappingVO> getEffective(String tenantId, String deviceId, String protocolVersion, String userId);

    /**
     * 整包替换设备键位映射；首次写入会自动 INSERT，否则按乐观锁更新。
     * deviceId 必填；服务端会校验设备是否存在并归属该 tenantId。
     */
    Result<KeyMappingVO> upsert(KeyMappingUpdateDTO dto, String userId);

    /**
     * 删除设备自定义映射，回退到租户级或默认预设。
     */
    Result<Void> reset(String tenantId, String deviceId, String protocolVersion, String userId);

    /**
     * 列出可用的默认预设。
     * @param protocolVersion 可空；为空时返回全部
     */
    Result<List<KeyPresetVO>> listPresets(String protocolVersion);
}
