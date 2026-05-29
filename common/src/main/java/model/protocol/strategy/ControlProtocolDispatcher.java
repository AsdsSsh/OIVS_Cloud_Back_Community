package model.protocol.strategy;

import model.mqtt.command.move.MoveCommand;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 控制协议策略分发器。
 * <p>
 * 根据解码后的帧对象自动匹配对应的 {@link ControlProtocolStrategy} 并执行映射。
 * <ul>
 *   <li>内置注册了 V1（0x01）和 V2（0x03）策略</li>
 *   <li>扩展新协议只需实现 {@link ControlProtocolStrategy} 并调用 {@link #register} 即可</li>
 * </ul>
 *
 * <b>使用方式</b>：
 * <pre>
 *   MoveCommand cmd = ControlProtocolDispatcher.INSTANCE.dispatch(decoded, deviceId);
 * </pre>
 */
public final class ControlProtocolDispatcher {

    /** 全局单例 */
    public static final ControlProtocolDispatcher INSTANCE = new ControlProtocolDispatcher();

    private final List<ControlProtocolStrategy> strategies = new CopyOnWriteArrayList<>();

    private ControlProtocolDispatcher() {
        // 内置注册 V1 / V2
        strategies.add(new ControlProtocolV1());
        strategies.add(new ControlProtocolV2());
    }

    /**
     * 注册自定义策略（运行时扩展）。
     */
    public void register(ControlProtocolStrategy strategy) {
        strategies.add(strategy);
    }

    /**
     * 根据解码对象自动匹配策略并映射为 MoveCommand。
     *
     * @param decoded  BinaryMessageRegistry 解码后的对象
     * @param deviceId 设备 ID
     * @return MoveCommand
     * @throws IllegalArgumentException 无匹配策略
     */
    public MoveCommand dispatch(Object decoded, String deviceId) {
        for (ControlProtocolStrategy strategy : strategies) {
            if (strategy.supports(decoded)) {
                return strategy.toMoveCommand(decoded, deviceId);
            }
        }
        throw new IllegalArgumentException(
                "无匹配的控制协议策略，解码类型: " + decoded.getClass().getSimpleName());
    }

    /**
     * 判断是否有策略支持该解码对象。
     */
    public boolean supports(Object decoded) {
        for (ControlProtocolStrategy strategy : strategies) {
            if (strategy.supports(decoded)) return true;
        }
        return false;
    }
}

