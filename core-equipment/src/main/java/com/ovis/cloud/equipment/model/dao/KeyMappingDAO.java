package com.ovis.cloud.equipment.model.dao;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 键位映射 - 数据库实体（位于 tenant_xxx.control_key_mapping）
 * <p>
 * 主维度为 (device_id, protocol_version)：每个设备在每个协议版本下仅一行。
 * 兼容历史数据：当 device_id 为 NULL 时，表示租户级回退映射（仅作为读路径回退）。
 * mapping 字段为 JSONB（在 DAO 层以字符串承载）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KeyMappingDAO {
    /** 主键 ID（UUID） */
    private String id;
    /** 所属租户 ID */
    private String tenantId;
    /** 所属设备 ID（新主维度；历史租户级回退记录可能为 null） */
    private String deviceId;
    /** 协议版本：v1（6 字节）/ v2（14 字节） */
    private String protocolVersion;
    /** 派生自的预设 ID，可空（自定义） */
    private String presetId;
    /** 完整映射 JSON（字符串形式，写库时 CAST 为 jsonb） */
    private String mapping;
    /** 乐观锁版本号 */
    private Long version;
    /** 最近一次修改人 userId */
    private String updatedBy;
    /** 创建时间 */
    private String createdAt;
    /** 更新时间 */
    private String updatedAt;
}

