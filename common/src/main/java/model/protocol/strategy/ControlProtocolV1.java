package model.protocol.strategy;

import model.enums.MQTTMesTypeEnum;
import model.mqtt.command.move.MoveCommand;
import model.protocol.ControlMessage;

/**
 * V1 控制协议策略（version=0x01，6 字节单 keyId 帧）。
 * <p>
 * 每帧携带一个 keyId，根据 keyId 映射到对应的速度轴或动作指令。
 * 无状态，每帧独立映射。
 */
public class ControlProtocolV1 implements ControlProtocolStrategy {

    private static final double ANALOG_CENTER = 32768.0;
    private static final double ANALOG_MAX    = 32767.0;
    private static final String MSG_VERSION   = "1.0";
    private static final String CONTROLLER    = "websocket";

    @Override
    public boolean supports(Object decoded) {
        return decoded instanceof ControlMessage;
    }

    @Override
    public MoveCommand toMoveCommand(Object decoded, String deviceId) {
        ControlMessage msg = (ControlMessage) decoded;

        MoveCommand.MoveCommandBuilder builder = MoveCommand.builder()
                .msg_type(MQTTMesTypeEnum.move_cmd)
                .msg_version(MSG_VERSION)
                .device_id(deviceId)
                .timestamp_ns((int) (System.currentTimeMillis() * 1_000_000))
                .controller(CONTROLLER)
                .linear_vel_x(0).linear_vel_y(0).linear_vel_z(0)
                .angular_vel_z(0)
                .target_roll(0)
                .action("").extra_json("");

        int keyId  = msg.getKeyId();
        int analog = msg.getAnalogValue();
        double speed = msg.getNormalizedSpeed();

        switch (keyId) {
            // ---- 方向键 ----
            case 0x01 -> builder.linear_vel_x(speed);
            case 0x02 -> builder.linear_vel_x(-speed);
            case 0x03 -> builder.angular_vel_z(speed);
            case 0x04 -> builder.angular_vel_z(-speed);
            case 0x05 -> builder.linear_vel_z(speed);
            case 0x06 -> builder.linear_vel_z(-speed);
            case 0x07 -> builder.linear_vel_y(speed);
            case 0x08 -> builder.linear_vel_y(-speed);

            // ---- 左摇杆 ----
            case 0x10 -> builder.linear_vel_y(normalize(analog));
            case 0x11 -> builder.linear_vel_x(normalize(analog));

            // ---- 右摇杆 ----
            case 0x12 -> builder.linear_vel_z(normalize(analog));
            case 0x13 -> builder.target_pitch(nullIfZero(normalize(analog)));

            // ---- 动作指令 ----
            case 0x30 -> builder.action("stop");
            case 0x31 -> builder.action("emergency_stop");
            case 0x32 -> builder.action("takeoff");
            case 0x33 -> builder.action("land");
            case 0x34 -> builder.action("return_home");
            case 0x35 -> { builder.action("stand"); builder.linear_vel_x(0); builder.linear_vel_y(0); builder.linear_vel_z(0); }
            case 0x36 -> { builder.action("sit");   builder.linear_vel_x(0); builder.linear_vel_y(0); builder.linear_vel_z(0); }

            default -> { /* 未映射 */ }
        }
        return builder.build();
    }

    private static double normalize(int analogValue) {
        return ((analogValue - ANALOG_CENTER) / ANALOG_MAX) * 5;
    }

    /** 值为 0 时返回 null，设备端不需要处理无变化的轴 */
    private static Double nullIfZero(double value) {
        return value == 0.0 ? null : value;
    }
}

