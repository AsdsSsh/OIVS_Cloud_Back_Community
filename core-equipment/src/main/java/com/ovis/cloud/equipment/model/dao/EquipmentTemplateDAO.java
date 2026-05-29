package com.ovis.cloud.equipment.model.dao;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 装备模板 - 数据库实体
 * 定义设备的通用属性和规格，实例从模板创建
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentTemplateDAO {
    /** 模板ID */
    private String id;
    /** 模板名称 */
    private String name;
    /** 设备类型/分类 */
    private String type;
    /** 模板描述 */
    private String description;
    /** 协议类型（JSON数组格式，支持多选）：mqtt / http / websocket */
    private String protocol;
    /** 模板图片URL */
    private String image;
    /** 数据模型（JSON 格式） */
    private String dataModel;
    /** 所属租户ID */
    private String tenantId;
    /** 创建时间 */
    private String createdAt;
    /** 更新时间 */
    private String updatedAt;
}

