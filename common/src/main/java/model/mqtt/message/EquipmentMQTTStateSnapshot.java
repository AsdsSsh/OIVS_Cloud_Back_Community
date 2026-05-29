package model.mqtt.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import model.constants.ProtocolType;

import java.util.List;
import java.util.Map;

/**
 * 设备状态快照上行消息
 * Topic: /oivs/{tenantId}/{deviceId}/state
 * <pre>
 * {
 *   "msg_type": "state_snapshot",
 *   "msg_version": "1.0",
 *   "device_id": "device_001",
 *   "timestamp_ns": 1773939888755142686,
 *   "trigger": "periodic",
 *   "fields": { ... }
 * }
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EquipmentMQTTStateSnapshot {

    private String msg_type;
    private String msg_version;
    private String device_id;
    /** 纳秒级时间戳 */
    private long timestamp_ns;
    /** 触发类型: periodic / event */
    private String trigger;
    private Fields fields;

    // ==================== 字段快照 ====================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Fields {
        private String device_id;
        private String template_id;
        private String device_type;
        private boolean online_status;
        private String current_controller;
        private String control_mode;
        private ProtocolType primary_uplink_protocol;
        /** key = 协议名（mqtt/websocket/tcp/udp/lora） */
        private Map<String, ProtocolStatus> protocol_table;
        private double battery_level;
        private Position position;
        private Velocity velocity;
        private Attitude attitude;
        private double linear_vel_limit;
        private double angular_vel_limit;
        private int error_code;
        private String task_id;
        private String task_stage;
        private int uptime_seconds;
        /** 媒体摄像头列表 */
        private List<MediaCamera> media_camera_list;
        /** 当前媒体协议: none / webrtc / ... */
        private String media_active_protocol;
        /** 当前活跃媒体通道数 */
        private int media_channel_count;
        /** 故障保护是否激活 */
        private boolean failsafe_active;
        /** CyberDog2 开关状态位 */
        private int cyberdog2_switch_status;
    }

    // ==================== 嵌套类型 ====================

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MediaCamera {
        /** 摄像头通道标识 */
        private String channel_id;
        /** 来源类型: ros_topic / camera_service / realsense_lifecycle */
        private String source_type;
        /** ROS Topic */
        private String ros_topic;
        /** 帧率 */
        private int fps;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProtocolStatus {
        private boolean available;
        private int latency_ms;
        private long last_check_ts;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Position {
        private double lat;
        private double lon;
        private double alt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Velocity {
        private double vx;
        private double vy;
        private double vz;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Attitude {
        private double roll;
        private double pitch;
        private double yaw;
    }
}

