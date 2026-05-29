package config;

/**
 * Redis Streams 常量定义。
 * <p>
 * 所有微服务间消息传递统一使用 Redis Streams。
 */
public final class RedisStreamConstants {

    private RedisStreamConstants() {}

    // ==================== Stream Keys ====================

    /** 运控指令 Stream key */
    public static final String STREAM_MOVE_CMD = "stream:move-cmd";

    /** 租户订阅通知 */
    public static final String STREAM_TENANT_SUBSCRIBE_REQUEST = "stream:tenant-subscribe-request";

    /** 设备订阅通知 */
    public static final String STREAM_DEVICE_SUBSCRIBE_REQUEST = "stream:device-subscribe-request";

    /** 设备指令下发请求 */
    public static final String STREAM_DEVICE_COMMAND_REQUEST = "stream:device-command-request";

    /** WebRTC 信令 */
    public static final String STREAM_WEBRTC_SIGNAL = "stream:webrtc-signal";

    /** 设备数据请求 */
    public static final String STREAM_DEVICE_DATA_REQUEST = "stream:device-data-request";

    /** 设备历史数据请求 */
    public static final String STREAM_DEVICE_HISTORY_REQUEST = "stream:device-history-request";

    /** 设备云端请求 */
    public static final String STREAM_DEVICE_CLOUD_REQUEST = "stream:device-cloud-request";

    // ==================== 上行 Stream Keys ====================

    /** 设备注册上行 */
    public static final String STREAM_DEVICE_SUBSCRIBE_UPLINK = "stream:device-subscribe-uplink";

    /** 设备通用数据上行 */
    public static final String STREAM_DEVICE_GENERAL_DATA_UPLINK = "stream:device-general-data-uplink";

    /** 设备心跳上行 */
    public static final String STREAM_DEVICE_HEARTBEAT_UPLINK = "stream:device-heartbeat-uplink";

    /** 设备状态上行 */
    public static final String STREAM_DEVICE_STATE_UPLINK = "stream:device-state-uplink";

    /** 设备媒体控制上行 */
    public static final String STREAM_DEVICE_MEDIA_CTRL_UPLINK = "stream:device-media-ctrl-uplink";

    /** 规划设备GPS数据上行 */
    public static final String STREAM_DEVICE_POSE_UPLINK = "stream:device-pose-uplink";

    /** 路径规划元数据派发（path-planning → message-engine） */
    public static final String STREAM_PATH_PLAN_METADATA = "stream:path-plan-metadata";

    // ==================== Consumer Group Names ====================

    /** message-engine 消费者组名 */
    public static final String GROUP_MESSAGE_ENGINE = "message-engine-group";

    /** core-equipment 消费者组名 */
    public static final String GROUP_CORE_EQUIPMENT = "core-equipment-group";

    /** handheld-terminal 消费者组名 */
    public static final String GROUP_HANDHELD_TERMINAL = "handheld-terminal-group";

    /** group-path-planning 消费者组名*/
    public static final String GROUP_PATH_PLANNING = "path-planning-group";

    // ==================== 全部 Stream Keys 列表（用于批量初始化消费者组） ====================

    public static final String[] ALL_STREAM_KEYS = {
            STREAM_MOVE_CMD,
            STREAM_TENANT_SUBSCRIBE_REQUEST,
            STREAM_DEVICE_SUBSCRIBE_REQUEST,
            STREAM_DEVICE_COMMAND_REQUEST,
            STREAM_WEBRTC_SIGNAL,
            STREAM_DEVICE_DATA_REQUEST,
            STREAM_DEVICE_HISTORY_REQUEST,
            STREAM_DEVICE_CLOUD_REQUEST,
            STREAM_DEVICE_SUBSCRIBE_UPLINK,
            STREAM_DEVICE_GENERAL_DATA_UPLINK,
            STREAM_DEVICE_HEARTBEAT_UPLINK,
            STREAM_DEVICE_STATE_UPLINK,
            STREAM_DEVICE_MEDIA_CTRL_UPLINK,
            STREAM_DEVICE_POSE_UPLINK,
            STREAM_PATH_PLAN_METADATA
    };

    /** Stream 最大长度（近似裁剪，防止无限增长） */
    public static final long STREAM_MAX_LEN = 10000;
}

