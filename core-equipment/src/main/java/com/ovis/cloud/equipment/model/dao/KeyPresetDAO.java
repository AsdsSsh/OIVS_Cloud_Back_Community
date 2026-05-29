package com.ovis.cloud.equipment.model.dao;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 键位映射默认预设 - 数据库实体（位于 sys_equipment.control_key_preset）
 * <p>
 * 全局共享，所有租户初始化时回退到此处的 is_default = true 行。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KeyPresetDAO {
    /** 预设 ID（如 default-v1 / default-v2） */
    private String id;
    /** 预设名称 */
    private String name;
    /** 协议版本：v1 / v2 */
    private String protocolVersion;
    /** 描述 */
    private String description;
    /** 完整映射 JSON（字符串形式，写库时 CAST 为 jsonb） */
    private String mapping;
    /** 是否为默认预设 */
    private Boolean isDefault;
    /** 创建时间 */
    private String createdAt;
    /** 更新时间 */
    private String updatedAt;
}

