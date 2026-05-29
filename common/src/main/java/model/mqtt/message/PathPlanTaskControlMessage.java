package model.mqtt.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 路径规划任务控制下行报文。
 * <p>
 * 发布主题：{@code /uran/core/downlink/task_ctrl}
 * <p>
 * 字段约定：
 * <ul>
 *   <li>{@code msg_version} 协议版本，固定 "1.0"</li>
 *   <li>{@code task_id} 任务 ID（来源于 Redis Stream payload.taskId）</li>
 *   <li>{@code action} 动作，固定 "start"</li>
 *   <li>{@code task_type} 任务类型，当前默认 "default_task"</li>
 *   <li>{@code task_params_json} metadata 整体序列化后的 JSON 字符串</li>
 *   <li>{@code timestamp_ns} 由 message-engine 在发布前生成的纪元纳秒</li>
 * </ul>
 */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PathPlanTaskControlMessage {

    private String msg_type;

    private String msg_version;

    private String task_id;

    private String action;

    private String task_type;

    /** 单个 ros_task_payload 的 JSON 字符串（即 metadata 整体序列化结果） */
    private String task_params_json;

    /** 纪元纳秒时间戳 */
    private Long timestamp_ns;
}

