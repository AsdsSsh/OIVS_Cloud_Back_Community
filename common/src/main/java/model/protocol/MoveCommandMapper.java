package model.protocol;

import model.mqtt.command.move.MoveCommand;
import model.protocol.strategy.ControlProtocolDispatcher;

/**
 * 控制帧 → MoveCommand 映射门面。
 * <p>
 * 内部委托给 {@link ControlProtocolDispatcher} 策略分发器，
 * 自动根据帧类型选择对应的协议策略。
 * <p>
 * 扩展新协议只需：
 * <ol>
 *   <li>在 common 中新增帧类（如 ControlFrameV3）</li>
 *   <li>新增策略类实现 {@link model.protocol.strategy.ControlProtocolStrategy}</li>
 *   <li>在 {@link ControlProtocolDispatcher} 中注册</li>
 * </ol>
 */
public final class MoveCommandMapper {

    private static final ControlProtocolDispatcher DISPATCHER = ControlProtocolDispatcher.INSTANCE;

    private MoveCommandMapper() {}

    /**
     * 将任意版本的解码帧映射为 MoveCommand（自动匹配策略）。
     *
     * @param decoded  BinaryMessageRegistry 解码后的对象（ControlMessage / ControlFrameV2 / ...）
     * @param deviceId 设备 ID
     * @return MoveCommand
     * @throws IllegalArgumentException 无匹配策略
     */
    public static MoveCommand toMoveCommand(Object decoded, String deviceId) {
        return DISPATCHER.dispatch(decoded, deviceId);
    }
}
