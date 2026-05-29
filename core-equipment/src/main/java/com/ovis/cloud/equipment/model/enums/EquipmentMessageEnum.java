package com.ovis.cloud.equipment.model.enums;

import lombok.Getter;

@Getter
public enum EquipmentMessageEnum {

    // 模板
    TEMPLATE_NOT_FOUND("TEMPLATE_NOT_FOUND", "装备模板不存在"),
    TEMPLATE_NAME_DUPLICATE("TEMPLATE_NAME_DUPLICATE", "装备模板名称已存在"),

    // 实例
    INSTANCE_NOT_FOUND("INSTANCE_NOT_FOUND", "装备实例不存在"),
    INSTANCE_BINDTO_TEMPLATE_NOT_FOUND("INSTANCE_BINDTO_TEMPLATE_NOT_FOUND", "装备实例绑定的模板不存在"),
    DEVICE_NOT_FOUND("DEVICE_NOT_FOUND", "指定的设备不存在或不属于当前租户"),

    // 通用
    TENANT_SCHEMA_NOT_FOUND("TENANT_SCHEMA_NOT_FOUND", "租户未付费"),
    TENANT_NOT_FOUND("TENANT_NOT_FOUND", "tenantID指定的租户不存在"),
    PERMISSION_DENIED("PERMISSION_DENIED", "无权查询该租户数据"),
    UNSUPPORTED_STATUS("UNSUPPORTED_STATUS", "不支持的状态类型"),

    // 键位映射
    KEY_MAPPING_INVALID("KEY_MAPPING_INVALID", "键位映射参数非法或协议版本不支持"),
    KEY_MAPPING_VERSION_CONFLICT("KEY_MAPPING_VERSION_CONFLICT", "键位映射版本冲突，请刷新后重试"),
    KEY_MAPPING_DUPLICATE_KEY("KEY_MAPPING_DUPLICATE_KEY", "键位映射存在重复按键，同一按键不可绑定到多个功能"),
    KEY_MAPPING_FUNCTION_MAP_REQUIRED("KEY_MAPPING_FUNCTION_MAP_REQUIRED", "键位映射缺少 functionMap 字段或结构非法"),
    KEY_MAPPING_LEGACY_REJECTED("KEY_MAPPING_LEGACY_REJECTED", "键位映射检测到已废弃的旧结构（keyMap），请改用 functionMap"),
    KEY_MAPPING_SCHEMA_VERSION_INVALID("KEY_MAPPING_SCHEMA_VERSION_INVALID", "键位映射 schemaVersion 必须为 2.0"),
    KEY_MAPPING_PROTOCOL_MISMATCH("KEY_MAPPING_PROTOCOL_MISMATCH", "mapping.protocolVersion 与请求 protocolVersion 不一致"),
    KEY_PRESET_NOT_FOUND("KEY_PRESET_NOT_FOUND", "未找到指定协议版本的默认键位预设");

    private final String code;
    private final String message;

    EquipmentMessageEnum(String code, String message) {
        this.code = code;
        this.message = message;
    }
}
