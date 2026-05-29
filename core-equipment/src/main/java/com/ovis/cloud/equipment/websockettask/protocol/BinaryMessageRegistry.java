package com.ovis.cloud.equipment.websockettask.protocol;

import model.protocol.ControlFrameV2;
import model.protocol.ControlMessage;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 二进制消息解码器注册中心。
 * 通过 {@code version} 字段（第一个字节）路由到不同的解码策略，
 * 后续新增协议版本只需实现 {@link MessageDecoder} 并注册即可，无需修改已有逻辑。
 */
public final class BinaryMessageRegistry {

    // 解码器函数式接口
    @FunctionalInterface
    public interface MessageDecoder<T> {
        T decode(byte[] data);
    }
    // version → decoder 的映射
    private static final Map<Integer, MessageDecoder<?>> DECODERS = new ConcurrentHashMap<>();

    static {
        // 注册 v1 协议解码器
        register(ControlMessage.CURRENT_VERSION, ControlMessage::decode);
        // 注册 v2 全轴控制协议解码器
        register(ControlFrameV2.CURRENT_VERSION, ControlFrameV2::decode);
    }


    //工具类禁止实例化
    private BinaryMessageRegistry() {}

    /**
     * 注册指定版本的解码器
     */
    public static <T> void register(int version, MessageDecoder<T> decoder) {
        DECODERS.put(version, decoder);
    }

    /**
     * 根据首字节 version 自动选择解码器并解析
     *
     * @return 解码后的消息对象（具体类型取决于版本）
     * @throws IllegalArgumentException 数据为空或版本未注册
     */
    public static Object decode(byte[] data) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("二进制数据不能为空");
        }

        int version = data[0] & 0xFF;
        MessageDecoder<?> decoder = DECODERS.get(version);
        if (decoder == null) {
            throw new IllegalArgumentException("未知协议版本: 0x" + String.format("%02X", version));
        }

        return decoder.decode(data);
    }

    /**
     * 判断某个版本是否已注册解码器
     */
    public static boolean isVersionSupported(int version) {
        return DECODERS.containsKey(version);
    }
}

