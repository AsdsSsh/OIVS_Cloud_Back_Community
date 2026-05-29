package model.protocol;

import lombok.extern.slf4j.Slf4j;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * V2 全轴控制帧 —— 一帧携带所有运动轴 + 动作指令。
 * <p>
 * 固定 <b>14 字节</b>，大端字节序：
 * <pre>
 *  Offset  Size  Field          Type    Range / 归一化
 *  ──────  ────  ─────────────  ──────  ──────────────────────
 *   0      1     version        uint8   固定 0x03
 *   1      1     action         uint8   动作指令编码（0=无动作）
 *   2-3    2     linear_vel_x   int16   -32767 ~ +32767 → -5.0 ~ +5.0
 *   4-5    2     linear_vel_y   int16   同上
 *   6-7    2     linear_vel_z   int16   同上
 *   8-9    2     angular_vel_z  int16   同上
 *  10-11   2     target_pitch   int16   同上
 *  12-13   2     target_yaw     int16   同上
 * </pre>
 * <b>action 编码表</b>：
 * <pre>
 *  0x00  无动作（纯速度控制）
 *  0x01  stop           停止
 *  0x02  emergency_stop 紧急停止
 *  0x03  takeoff        起飞
 *  0x04  land           降落
 *  0x05  return_home    返航
 *  0x06  stand          站立
 *  0x07  sit            坐下
 * </pre>
 * 前端只需在每个定时周期组装一帧，把当前所有摇杆 / 按键状态合并后一次发送。
 */
@Slf4j
public class ControlFrameV2 {

    public static final int  FIXED_LENGTH    = 14;
    public static final byte CURRENT_VERSION = 0x03;

    // ==================== action 常量 ====================
    public static final int ACTION_NONE           = 0x00;
    public static final int ACTION_STOP           = 0x01;
    public static final int ACTION_EMERGENCY_STOP = 0x02;
    public static final int ACTION_TAKEOFF        = 0x03;
    public static final int ACTION_LAND           = 0x04;
    public static final int ACTION_RETURN_HOME    = 0x05;
    public static final int ACTION_STAND          = 0x06;
    public static final int ACTION_SIT            = 0x07;

    private final int version;
    private final int action;
    private final short linearVelX;
    private final short linearVelY;
    private final short linearVelZ;
    private final short angularVelZ;
    private final short targetPitch;
    private final short targetYaw;

    public ControlFrameV2(int version, int action,
                          short linearVelX, short linearVelY, short linearVelZ,
                          short angularVelZ, short targetPitch, short targetYaw) {
        this.version     = version;
        this.action      = action;
        this.linearVelX  = linearVelX;
        this.linearVelY  = linearVelY;
        this.linearVelZ  = linearVelZ;
        this.angularVelZ = angularVelZ;
        this.targetPitch = targetPitch;
        this.targetYaw   = targetYaw;
    }

    // ==================== 编解码 ====================

    public static ControlFrameV2 decode(byte[] data) {
        if (data == null || data.length < FIXED_LENGTH) {
            log.error("[ControlFrameV2.decode] 长度不足，期望 {} 字节，实际 {}，帧丢弃",
                    FIXED_LENGTH, (data == null ? 0 : data.length));
            throw new IllegalArgumentException(
                    "二进制数据长度不足，期望至少 " + FIXED_LENGTH + " 字节，实际 "
                            + (data == null ? 0 : data.length));
        }
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN);
        int   version     = buf.get() & 0xFF;
        int   action      = buf.get() & 0xFF;
        short linearVelX  = buf.getShort();
        short linearVelY  = buf.getShort();
        short linearVelZ  = buf.getShort();
        short angularVelZ = buf.getShort();
        short targetPitch = buf.getShort();
        short targetYaw   = buf.getShort();
        return new ControlFrameV2(version, action,
                linearVelX, linearVelY, linearVelZ,
                angularVelZ, targetPitch, targetYaw);
    }

    public byte[] encode() {
        ByteBuffer buf = ByteBuffer.allocate(FIXED_LENGTH).order(ByteOrder.BIG_ENDIAN);
        buf.put((byte) version);
        buf.put((byte) action);
        buf.putShort(linearVelX);
        buf.putShort(linearVelY);
        buf.putShort(linearVelZ);
        buf.putShort(angularVelZ);
        buf.putShort(targetPitch);
        buf.putShort(targetYaw);
        return buf.array();
    }

    // ==================== Getter ====================

    public int   getVersion()      { return version; }
    public int   getAction()       { return action; }
    public short getLinearVelX()   { return linearVelX; }
    public short getLinearVelY()   { return linearVelY; }
    public short getLinearVelZ()   { return linearVelZ; }
    public short getAngularVelZ()  { return angularVelZ; }
    public short getTargetPitch()  { return targetPitch; }
    public short getTargetYaw()    { return targetYaw; }

    // ==================== 归一化 ====================

    private static final double MAX_VAL = 32767.0;
    private static final double SCALE   = 5.0;

    /** int16 → -5.0 ~ +5.0 */
    public double normalizedLinearVelX()  { return linearVelX  / MAX_VAL * SCALE; }
    public double normalizedLinearVelY()  { return linearVelY  / MAX_VAL * SCALE; }
    public double normalizedLinearVelZ()  { return linearVelZ  / MAX_VAL * SCALE; }
    public double normalizedAngularVelZ() { return angularVelZ / MAX_VAL * SCALE; }
    public double normalizedTargetPitch() { return targetPitch / MAX_VAL * SCALE; }
    public double normalizedTargetYaw()   { return targetYaw   / MAX_VAL * SCALE; }

    /** action 编码 → 字符串 */
    public String actionName() {
        return switch (action) {
            case ACTION_STOP           -> "stop";
            case ACTION_EMERGENCY_STOP -> "emergency_stop";
            case ACTION_TAKEOFF        -> "takeoff";
            case ACTION_LAND           -> "land";
            case ACTION_RETURN_HOME    -> "return_home";
            case ACTION_STAND          -> "stand";
            case ACTION_SIT            -> "sit";
            default                    -> "";
        };
    }

    @Override
    public String toString() {
        return String.format(
                "ControlFrameV2{action=%s, velX=%d, velY=%d, velZ=%d, angZ=%d, pitch=%d, yaw=%d}",
                actionName().isEmpty() ? "none" : actionName(),
                linearVelX, linearVelY, linearVelZ,
                angularVelZ, targetPitch, targetYaw);
    }
}

