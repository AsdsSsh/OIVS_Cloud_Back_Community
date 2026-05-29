package model.protocol;

import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 控制二进制消息（前端 core-equipment 与手持终端 handheld-terminal 共用）。
 * <p>
 * 固定 6 字节，大端字节序：
 * <pre>
 *  Byte 0  : version      (uint8)
 *  Byte 1  : keyId        (uint8)
 *  Byte 2  : eventType    (uint8)
 *  Byte 3-4: analogValue  (uint16)
 *  Byte 5  : speed        (uint8)
 * </pre>
 * 具体规定见 docs/websocket-binary-protocol.md
 */
@Slf4j
public class ControlMessage {

    public static final int FIXED_LENGTH = 6;
    public static final byte CURRENT_VERSION = 0x01;

    /** 事件类型常量：按下 */
    public static final int EVENT_PRESS   = 0;
    /** 事件类型常量：释放 */
    public static final int EVENT_RELEASE = 1;

    /** 协议版本 */
    private final int version;
    /** 按键 ID（0~255） */
    private final int keyId;
    /** 事件类型 */
    private final int eventType;
    /** 摇杆 / 模拟量值 */
    private final int analogValue;
    /** 固定速度（0~255） */
    private final int speed;

    public ControlMessage(int version, int keyId, int eventType, int analogValue, int speed) {
        this.version = version;
        this.keyId = keyId;
        this.eventType = eventType;
        this.analogValue = analogValue;
        this.speed = speed;
    }

    /**
     * 从字节数组解析消息（大端字节序）。
     */
    public static ControlMessage decode(byte[] data) {
        if (data == null || data.length < FIXED_LENGTH) {
            log.error("[ControlMessage.decode] 二进制数据长度不足，期望至少 {} 字节，实际 {}, 帧丢弃",
                    FIXED_LENGTH, (data == null ? 0 : data.length));
            throw new IllegalArgumentException(
                    "二进制数据长度不足，期望至少 " + FIXED_LENGTH + " 字节，实际 "
                            + (data == null ? 0 : data.length));
        }

        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN);
        int version     = buf.get() & 0xFF;
        int keyId       = buf.get() & 0xFF;
        int eventType   = buf.get() & 0xFF;
        int analogValue = buf.getShort() & 0xFFFF;
        int speed       = buf.get() & 0xFF;

        return new ControlMessage(version, keyId, eventType, analogValue, speed);
    }

    /**
     * 将消息编码为字节数组（大端字节序）。
     */
    public byte[] encode() {
        ByteBuffer buf = ByteBuffer.allocate(FIXED_LENGTH).order(ByteOrder.BIG_ENDIAN);
        buf.put((byte) version);
        buf.put((byte) keyId);
        buf.put((byte) eventType);
        buf.putShort((short) analogValue);
        buf.put((byte) speed);
        return buf.array();
    }

    // ==================== Getter ====================

    public int getVersion()     { return version; }
    public int getKeyId()       { return keyId; }
    public int getEventType()   { return eventType; }
    public int getAnalogValue() { return analogValue; }
    public int getSpeed()       { return speed; }

    /**
     * 将 speed（0~255）归一化为 0.0 ~ 5.0
     */
    public double getNormalizedSpeed() {
        return speed / 255.0 * 5;
    }

    @Override
    public String toString() {
        return String.format("ControlMessage{version=0x%02X, keyId=0x%02X, eventType=%d, analogValue=%d, speed=%d}",
                version, keyId, eventType, analogValue, speed);
    }
}

