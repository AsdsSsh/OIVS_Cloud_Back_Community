package model.protocol.strategy;

import model.mqtt.command.move.MoveCommand;

/**
 * 控制协议策略接口。
 * 不同版本的二进制帧实现各自的映射逻辑，
 * 由 ControlProtocolDispatcher 根据解码结果自动选择。
 */
public interface ControlProtocolStrategy {

    /**
     * 判断本策略是否支持处理该解码对象。
     */
    boolean supports(Object decoded);

    /**
     * 将解码后的帧对象映射为 {@link MoveCommand}。
     *
     * @param decoded  BinaryMessageRegistry 解码后的对象
     * @param deviceId 设备 ID
     * @return MoveCommand
     */
    MoveCommand toMoveCommand(Object decoded, String deviceId);
}

