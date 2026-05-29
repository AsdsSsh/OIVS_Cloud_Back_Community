package model.protocol.strategy;

import model.enums.MQTTMesTypeEnum;
import model.mqtt.command.move.MoveCommand;
import model.protocol.ControlFrameV2;

/**
 * V2 控制协议策略（version=0x03，14 字节全轴帧）。
 * <p>
 * 一帧携带所有运动轴 + 动作指令，直接透传，无需 keyId 分支。
 */
public class ControlProtocolV2 implements ControlProtocolStrategy {

    private static final String MSG_VERSION = "1.0";
    private static final String CONTROLLER  = "websocket";

    @Override
    public boolean supports(Object decoded) {
        return decoded instanceof ControlFrameV2;
    }

    @Override
    public MoveCommand toMoveCommand(Object decoded, String deviceId) {
        ControlFrameV2 frame = (ControlFrameV2) decoded;

        return MoveCommand.builder()
                .msg_type(MQTTMesTypeEnum.move_cmd)
                .msg_version(MSG_VERSION)
                .device_id(deviceId)
                .timestamp_ns((int) (System.currentTimeMillis() * 1_000_000))
                .controller(CONTROLLER)
                .linear_vel_x(frame.normalizedLinearVelX())
                .linear_vel_y(frame.normalizedLinearVelY())
                .linear_vel_z(frame.normalizedLinearVelZ())
                .angular_vel_z(frame.normalizedAngularVelZ())
                .target_roll(0)
                .target_pitch(nullIfZero(frame.normalizedTargetPitch()))
                .target_yaw(nullIfZero(frame.normalizedTargetYaw()))
                .action(frame.actionName())
                .extra_json("")
                .build();
    }

    /** 值为 0 时返回 null，设备端不需要处理无变化的轴 */
    private static Double nullIfZero(double value) {
        return value == 0.0 ? null : value;
    }
}

