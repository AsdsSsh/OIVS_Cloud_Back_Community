package com.ovis.cloud.messageengine.model;

import model.constants.ProtocolType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 指令下发结果 - 通过 Redis Stream 回传给 core-equipment
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommandResult {
    /** 关联的指令ID */
    private String commandId;
    /** 目标设备ID */
    private String deviceId;
    /** 是否成功 */
    private boolean success;
    /** 使用的协议 */
    private ProtocolType protocol;
    /** 结果消息 */
    private String message;
    /** 设备返回的数据（如有） */
    private Map<String, Object> responseData;
    /** 完成时间戳 */
    private Long timestamp;
    /** 租户ID */
    private String tenantId;
}

