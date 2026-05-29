package com.ovis.cloud.equipment.model.enums;


import lombok.Getter;

@Getter
public enum EquipmentDbEnum {

    INSTANCE_TABLE("equipment_instance"),
    TEMPLATE_TABLE("equipment_template"),
    KEY_MAPPING_TABLE("control_key_mapping");


    private final String value;


    EquipmentDbEnum(String value) {
        this.value = value;
    }

}
