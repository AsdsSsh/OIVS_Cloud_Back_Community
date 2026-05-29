package com.ovis.cloud.equipment.model.enums;

import lombok.Getter;

/**
 * 装备实例运行状态
 */
@Getter
public enum EquipmentStatusEnum {

    ONLINE("online", "在线"),
    OFFLINE("offline", "离线"),
    WARNING("warning", "告警"),
    ERROR("error", "错误");

    private final String code;
    private final String description;

    EquipmentStatusEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }
}

