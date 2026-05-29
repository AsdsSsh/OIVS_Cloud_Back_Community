package model.mqtt.message;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import model.constants.ProtocolType;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentMQTTHeartbeatUplink {


    private String msg_type;
    private String msg_version;
    private String device_id;
    private Integer timestamp_ms;
    private String online;
    private Integer uptime_seconds;
    private double battery_level;
    private String control_mode;
    private String current_controller;
    private ProtocolType primary_uplink_protocol;
    private Map<String , Boolean> protocol_table;
    private Map<String , Double> position;
    private Integer error_code;
    private String data_type;
}
