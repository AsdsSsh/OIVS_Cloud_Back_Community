package model.mqtt.command.move;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import model.enums.MQTTMesTypeEnum;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MoveCommand {
    private MQTTMesTypeEnum msg_type;
    private String msg_version;
    private String device_id;
    private Integer timestamp_ns;
    private String controller;
    private double linear_vel_x;
    private double linear_vel_y;
    private double linear_vel_z;
    private double angular_vel_z;
    private double target_roll;
    private Double target_pitch;
    private Double target_yaw;
    private String action;
    private String extra_json;
}
