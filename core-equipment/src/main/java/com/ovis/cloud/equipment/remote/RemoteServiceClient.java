package com.ovis.cloud.equipment.remote;

import config.RedisStreamConstants;
import config.RedisStreamPublisher;
import model.mqtt.command.move.MoveCommand;
import cn.hutool.json.JSONConfig;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.connection.stream.StringRecord;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 远程服务调用客户端（Redis Streams）
 * <ul>
 *   <li>运控指令（MoveCommand）通过 Redis Streams 发送到 message-engine（低延迟）</li>
 *   <li>其他消息（设备订阅、WebRTC 信令等）也通过 Redis Streams</li>
 * </ul>
 */
@Slf4j
@Component
public class RemoteServiceClient {

    private final RedisStreamPublisher streamPublisher;

    public RemoteServiceClient(RedisStreamPublisher streamPublisher) {
        this.streamPublisher = streamPublisher;
    }

    // ==================== 租户 MQTT 订阅通知 ====================

    /**
     * 通知 message-engine 为指定租户订阅 MQTT 上行注册 Topiccore-equipment                        message-engine
          |                                      |
          |  Redis Stream: stream:tenant-subscribe-request
          |  ["tenant-001", "tenant-002"]        |
          |------------------------------------->|
          |                        onTenantSubscribeRequest()
          |                             ↓
          |                   subscribeTenant("tenant-001")
          |                   subscribeTenant("tenant-002")
          |                             ↓
          |                   MQTT subscribe:
          |                     /oivs/tenant-001/up
          |                     /oivs/tenant-002/up
          |                             ↓
          |              设备发送 JSON → handleSubscribeRequest()
          |                             ↓
          |                   subscribeDevice(tenantId, deviceId)
          |                     /oivs/tenant-001/dev-abc/up
          |                     /oivs/tenant-001/dev-abc/heartbeat
          |                     /oivs/tenant-001/dev-abc/state
     *
     * @param tenantId 租户ID
     */
    public void notifyTenantSubscribe(String tenantId) {
        streamPublisher.publish(RedisStreamConstants.STREAM_TENANT_SUBSCRIBE_REQUEST, tenantId);
        log.info("已发送租户订阅通知 stream={}, tenantId={}", RedisStreamConstants.STREAM_TENANT_SUBSCRIBE_REQUEST, tenantId);
    }

    /**
     * 通知 message-engine 批量订阅多个租户的 MQTT 上行注册 Topic
     *
     * @param tenantIds 租户ID列表
     */
    public void notifyTenantSubscribeBatch(List<String> tenantIds) {
        String message = JSONUtil.toJsonStr(tenantIds);
        streamPublisher.publish(RedisStreamConstants.STREAM_TENANT_SUBSCRIBE_REQUEST, message);
        log.info("已发送批量租户订阅通知 stream={}, count={}", RedisStreamConstants.STREAM_TENANT_SUBSCRIBE_REQUEST, tenantIds.size());
    }



    /**
     * 通知 message-engine 为指定租户下的设备订阅 MQTT 上行 Topic
     * <pre>
     * core-equipment                        message-engine
     *       |                                      |
     *       |  Redis Stream: stream:device-subscribe-request
     *       |  {"tenantId":"t1","deviceId":"d1"}   |
     *       |------------------------------------->|
     *       |                       onDeviceSubscribeRequest()
     *       |                             ↓
     *       |                   subscribeDevice("t1", "d1")
     *       |                     /oivs/t1/d1/up
     *       |                     /oivs/t1/d1/heartbeat
     *       |                     /oivs/t1/d1/state
     * </pre>
     *
     * @param tenantId 租户ID
     * @param deviceId 设备ID
     */
    public void notifyDeviceSubscribe(String tenantId, String deviceId) {
        String message = JSONUtil.toJsonStr(Map.of(
                "tenantId", tenantId,
                "deviceId", deviceId
        ));
        streamPublisher.publish(RedisStreamConstants.STREAM_DEVICE_SUBSCRIBE_REQUEST, deviceId, message);
        log.info("已发送设备订阅通知 stream={}, tenantId={}, deviceId={}",
                RedisStreamConstants.STREAM_DEVICE_SUBSCRIBE_REQUEST, tenantId, deviceId);
    }


    /**
     * 发送请求：获取设备最新上报数据
     * 消息发送到 Redis Stream，由 message-engine 服务消费处理后回传结果
     *
     * @param instanceId 设备实例ID
     */
    public void requestLatestDeviceData(String instanceId) {
        String message = JSONUtil.toJsonStr(Map.of("instanceId", instanceId));
        streamPublisher.publish(RedisStreamConstants.STREAM_DEVICE_DATA_REQUEST, instanceId, message);
        log.info("已发送设备数据请求 stream={}, instanceId={}", RedisStreamConstants.STREAM_DEVICE_DATA_REQUEST, instanceId);
    }

    /**
     * 发送请求：获取设备历史数据
     *
     * @param instanceId 设备实例ID
     * @param startTime  开始时间
     * @param endTime    结束时间
     */
    public void requestDeviceHistory(String instanceId, String startTime, String endTime) {
        String message = JSONUtil.toJsonStr(Map.of(
                "instanceId", instanceId,
                "startTime", startTime,
                "endTime", endTime
        ));
        streamPublisher.publish(RedisStreamConstants.STREAM_DEVICE_HISTORY_REQUEST, instanceId, message);
        log.info("已发送设备历史数据请求 stream={}, instanceId={}", RedisStreamConstants.STREAM_DEVICE_HISTORY_REQUEST, instanceId);
    }



    /**
     * 发送设备指令下发请求
     * 消息发送到 Redis Stream，由 message-engine 服务消费并执行指令下发
     *
     * @param instanceId 设备实例ID
     * @param command    指令内容
     */
    public void sendDeviceCommand(String instanceId, Map<String, Object> command) {
        String message = JSONUtil.toJsonStr(Map.of(
                "instanceId", instanceId,
                "command", command
        ));
        streamPublisher.publish(RedisStreamConstants.STREAM_DEVICE_COMMAND_REQUEST, instanceId, message);
        log.info("已发送设备指令 stream={}, instanceId={}", RedisStreamConstants.STREAM_DEVICE_COMMAND_REQUEST, instanceId);
    }


    /**
     * 将 WebSocket 按键映射后的 MoveCommand 通过 Redis Streams 发送到 message-engine，
     * 由 message-engine 通过 MQTT 下发给设备。
     *
     * @param tenantId    租户 ID
     * @param deviceId    设备 ID
     * @param moveCommand 运控指令
     * @param wsReceiveMs WebSocket 收到二进制帧的时刻 (epoch ms)，用于端到端延迟统计
     */
    public void sendMoveCommand(String tenantId, String deviceId, MoveCommand moveCommand, long wsReceiveMs) {
        String payload = JSONUtil.parse(moveCommand, JSONConfig.create().setIgnoreNullValue(false)).toString();
        long streamProduceMs = System.currentTimeMillis();

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("tenantId", tenantId);
        fields.put("deviceId", deviceId);
        fields.put("payload", payload);
        fields.put("wsReceiveMs", String.valueOf(wsReceiveMs));
        fields.put("streamProduceMs", String.valueOf(streamProduceMs));

        StringRecord record = StreamRecords.string(fields)
                .withStreamKey(RedisStreamConstants.STREAM_MOVE_CMD);
        streamPublisher.publishRaw(record);

        log.debug("[CE] 已发送运控指令(Redis Stream), tenantId={}, deviceId={}, ceProcess={}ms",
                tenantId, deviceId, streamProduceMs - wsReceiveMs);
    }





    /**
     * 发送 WebRTC 信令消息到 message-engine
     */
    public void sentSignalMessage(String targetId, String messageJson) {
        streamPublisher.publish(RedisStreamConstants.STREAM_WEBRTC_SIGNAL, targetId, messageJson);
        log.info("[RedisStream] WebRTC 信令消息发送成功, stream={}, targetId={}",
                RedisStreamConstants.STREAM_WEBRTC_SIGNAL, targetId);
    }
}
