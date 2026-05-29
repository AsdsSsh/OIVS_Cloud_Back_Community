package com.ovis.cloud.equipment.model.dao;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 装备实例 - 数据库实体
 * 具体设备实例，可选关联模板
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentInstanceDAO {
    /** 实例ID */
    private String id;
    /** 实例名称 */
    private String name;
    /** 关联的模板ID（可选） */
    private String templateId;
    /** 设备类型（用于展示/搜索） */
    private String type;
    /** 描述 */
    private String description;
    /** 协议类型（JSON数组，支持多选）：mqtt / http / websocket */
    private String protocol;
    /** 设备图片URL */
    private String image;
    /** 数据模型（JSON 格式） */
    private String dataModel;
    /** 当前设备数据（JSON 格式） */
    private String currentData;
    /** 位置信息（JSON 格式，含 latitude/longitude/address） */
    private String location;
    /** 设备标签（JSON数组） */
    private String tags;
    /** 所属租户ID */
    private String tenantId;
    /** 最后在线时间 */
    private String lastOnlineTime;
    /** 创建时间 */
    private String createdAt;
    /** 更新时间 */
    private String updatedAt;
}

