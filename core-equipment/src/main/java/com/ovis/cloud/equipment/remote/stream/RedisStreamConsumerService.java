package com.ovis.cloud.equipment.remote.stream;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.ovis.cloud.equipment.model.http.dto.EquipmentInstanceCreateDTO;
import com.ovis.cloud.equipment.model.http.dto.EquipmentTemplateCreateDTO;
import com.ovis.cloud.equipment.model.vo.EquipmentInstanceVO;
import com.ovis.cloud.equipment.model.vo.EquipmentTemplateVO;
import com.ovis.cloud.equipment.service.device.DeviceOnlineService;
import com.ovis.cloud.equipment.service.instance.EquipmentInstanceServiceI;
import com.ovis.cloud.equipment.service.template.EquipmentTemplateServiceI;
import com.ovis.cloud.equipment.websockettask.SignalingSessionManager;
import com.ovis.cloud.equipment.websockettask.WebSocketSessionManager;
import model.constants.ProtocolType;
import model.mqtt.message.EquipmentMQTTHeartbeatUplink;
import model.mqtt.message.EquipmentMQTTStateSnapshot;
import model.webrtcmessage.WebRTCToMessage;
import model.statics.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;


/**
 * Redis Stream 消费者
 * 接收其他微服务通过 Redis Stream 回传的设备相关数据。
 * 消费者注册在 {@link com.ovis.cloud.equipment.config.RedisStreamConsumerConfig} 中。
 */
@Slf4j
@Component
public class RedisStreamConsumerService {

    private final EquipmentTemplateServiceI templateService;
    private final EquipmentInstanceServiceI instanceService;
    private final WebSocketSessionManager sessionManager;
    private final SignalingSessionManager signalingSessionManager;
    private final DeviceOnlineService deviceOnlineService;

    public RedisStreamConsumerService(EquipmentTemplateServiceI templateService,
                                EquipmentInstanceServiceI instanceService,
                                WebSocketSessionManager sessionManager,
                                SignalingSessionManager signalingSessionManager,
                                DeviceOnlineService deviceOnlineService) {
        this.templateService = templateService;
        this.instanceService = instanceService;
        this.sessionManager = sessionManager;
        this.signalingSessionManager = signalingSessionManager;
        this.deviceOnlineService = deviceOnlineService;
    }

    /**
     * 消费：设备上行注册消息
     */
    public void onDeviceSubscribeUplink(String message) {
        log.info("[RedisStream] 收到设备上行注册消息: {}", message);
        model.mqtt.DeviceSubscribeRequest request = JSONUtil.toBean(message, model.mqtt.DeviceSubscribeRequest.class);

        String tenantId = request.getTenantId();
        String deviceId = request.getDeviceId();
        String templateId = request.getTemplateId();

        if (tenantId == null || tenantId.isBlank() || deviceId == null || deviceId.isBlank()) {
            log.warn("[RedisStream] 设备注册消息缺少 tenantId 或 deviceId, 丢弃");
            return;
        }

        String createdTemplateId = null;
        if (templateId != null && !templateId.isBlank()) {
            createdTemplateId = ensureTemplate(tenantId, templateId);
        } else {
            log.warn("[装备模板注册] 该ID指定的模板已存在");
        }

        createInstance(tenantId, deviceId, createdTemplateId);
        deviceOnlineService.markOnline(deviceId);
    }

    private String ensureTemplate(String tenantId, String templateId) {
        EquipmentTemplateCreateDTO dto = new EquipmentTemplateCreateDTO(
                templateId, "auto", "设备自动注册创建的模板",
                List.of(ProtocolType.MQTT), null, null, tenantId
        );
        try {
            Result<EquipmentTemplateVO> result = templateService.create(dto, tenantId);
            if (result.getReceive() != null) {
                EquipmentTemplateVO vo = result.getReceive();
                log.info("[设备注册] 模板创建成功, tenant={}, templateName={}, id={}", tenantId, templateId, vo.getId());
                return vo.getId();
            } else {
                log.info("[设备注册] 模板已存在或创建跳过, tenant={}, templateName={}, msg={}", tenantId, templateId, result.getDescription());
                return null;
            }
        } catch (Exception e) {
            log.error("[设备注册] 模板创建异常, tenant={}, templateName={}, error={}", tenantId, templateId, e.getMessage(), e);
            return null;
        }
    }

    private void createInstance(String tenantId, String deviceId, String templateId) {
        EquipmentInstanceCreateDTO dto = new EquipmentInstanceCreateDTO(
                deviceId, templateId, "auto", "设备自动注册创建的实例",
                List.of(ProtocolType.MQTT), null, null, null, null, tenantId
        );
        try {
            Result<EquipmentInstanceVO> result = instanceService.create(dto, tenantId);
            if (result.getReceive() != null) {
                EquipmentInstanceVO vo = result.getReceive();
                log.info("[设备注册] 实例创建成功, tenant={}, deviceId={}, instanceId={}", tenantId, deviceId, vo.getId());
            } else {
                log.warn("[设备注册] 实例创建失败, tenant={}, deviceId={}, msg={}", tenantId, deviceId, result.getDescription());
            }
        } catch (Exception e) {
            log.error("[设备注册] 实例创建异常, tenant={}, deviceId={}, error={}", tenantId, deviceId, e.getMessage(), e);
        }
    }

    public void onDeviceDataResponse(String message) {
        log.info("收到设备数据响应: {}", message);
    }

    /**
     * 消费：设备状态变更事件
     */
    public void onDeviceStatusChange(String message) {
        log.info("[core-equipment][RedisStream][state_snapshot]: {}", message);
        EquipmentMQTTStateSnapshot stateSnapshot = JSONUtil.toBean(message, EquipmentMQTTStateSnapshot.class);
        deviceOnlineService.markOnline(stateSnapshot.getDevice_id());

        // 提取并缓存摄像头通道列表
        if (stateSnapshot.getFields() != null
                && stateSnapshot.getFields().getMedia_camera_list() != null
                && !stateSnapshot.getFields().getMedia_camera_list().isEmpty()) {
            List<String> channelIds = stateSnapshot.getFields().getMedia_camera_list().stream()
                    .map(EquipmentMQTTStateSnapshot.MediaCamera::getChannel_id)
                    .filter(id -> id != null && !id.isBlank())
                    .toList();
            deviceOnlineService.saveCameraChannels(stateSnapshot.getDevice_id(), channelIds);
        }

        sessionManager.sendText(stateSnapshot.getDevice_id(),
                buildStateSnapshotJson(stateSnapshot));
    }

    /**
     * 将设备状态快照构建为前端推送 JSON（包含所有重要字段）
     */
    private String buildStateSnapshotJson(EquipmentMQTTStateSnapshot ss) {
        EquipmentMQTTStateSnapshot.Fields f = ss.getFields();

        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("msgType", "state_snapshot");
        payload.put("device_id", ss.getDevice_id());
        payload.put("timestamp", ss.getTimestamp_ns());
        payload.put("trigger", ss.getTrigger() != null ? ss.getTrigger() : "");

        if (f != null) {
            payload.put("online_status", f.isOnline_status());
            payload.put("battery_level", f.getBattery_level());
            payload.put("control_mode", f.getControl_mode() != null ? f.getControl_mode() : "");
            payload.put("current_controller", f.getCurrent_controller() != null ? f.getCurrent_controller() : "");
            payload.put("primary_uplink_protocol", f.getPrimary_uplink_protocol() != null ? f.getPrimary_uplink_protocol().name() : "");
            payload.put("protocol_table", f.getProtocol_table() != null ? f.getProtocol_table() : Map.of());
            payload.put("position", f.getPosition() != null ? f.getPosition() : Map.of());
            payload.put("velocity", f.getVelocity() != null ? f.getVelocity() : Map.of());
            payload.put("attitude", f.getAttitude() != null ? f.getAttitude() : Map.of());
            payload.put("linear_vel_limit", f.getLinear_vel_limit());
            payload.put("angular_vel_limit", f.getAngular_vel_limit());
            payload.put("error_code", f.getError_code());
            payload.put("task_id", f.getTask_id() != null ? f.getTask_id() : "");
            payload.put("task_stage", f.getTask_stage() != null ? f.getTask_stage() : "");
            payload.put("uptime_seconds", f.getUptime_seconds());
            payload.put("media_camera_list", f.getMedia_camera_list() != null ? f.getMedia_camera_list() : List.of());
            payload.put("media_active_protocol", f.getMedia_active_protocol() != null ? f.getMedia_active_protocol() : "none");
            payload.put("media_channel_count", f.getMedia_channel_count());
            payload.put("failsafe_active", f.isFailsafe_active());
        }

        return JSONUtil.toJsonStr(payload);
    }

    /**
     * 消费：设备心跳
     */
    public void onDeviceHeartBeat(String message) {
        log.info("[core-equipment][RedisStream][DEVICE_HEARTBEAT]: {}", message);
        EquipmentMQTTHeartbeatUplink hb = JSONUtil.toBean(message, EquipmentMQTTHeartbeatUplink.class);
        deviceOnlineService.markOnline(hb.getDevice_id());

        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("msgType", "heartbeat");
        payload.put("device_id", hb.getDevice_id());
        payload.put("timestamp", hb.getTimestamp_ms() != null ? hb.getTimestamp_ms() : 0);
        payload.put("online", hb.getOnline() != null ? hb.getOnline() : "unknown");
        payload.put("uptime_seconds", hb.getUptime_seconds() != null ? hb.getUptime_seconds() : 0);
        payload.put("battery_level", hb.getBattery_level());
        payload.put("control_mode", hb.getControl_mode() != null ? hb.getControl_mode() : "");
        payload.put("current_controller", hb.getCurrent_controller() != null ? hb.getCurrent_controller() : "");
        payload.put("primary_uplink_protocol", hb.getPrimary_uplink_protocol() != null ? hb.getPrimary_uplink_protocol().name() : "");
        payload.put("protocol_table", hb.getProtocol_table() != null ? hb.getProtocol_table() : Map.of());
        payload.put("position", hb.getPosition() != null ? hb.getPosition() : Map.of());
        payload.put("error_code", hb.getError_code() != null ? hb.getError_code() : 0);

        sessionManager.sendText(hb.getDevice_id(), JSONUtil.toJsonStr(payload));
    }

    /**
     * 消费：设备上行媒体控制信令
     */
    public void onDeviceMediaControl(String message) {
        log.info("[core-equipment][RedisStream][DEVICE_MEDIA_CTRL]: {}", message);
        try {
            JSONObject json = JSONUtil.parseObj(message);
            String deviceId = json.getStr("device_id");
            String payloadStr = json.getStr("payload");

            if (deviceId == null || deviceId.isBlank()) {
                log.warn("[DEVICE_MEDIA_CTRL] 缺少 device_id，丢弃");
                return;
            }
            if (payloadStr == null || payloadStr.isBlank()) {
                log.warn("[DEVICE_MEDIA_CTRL] 缺少 payload，deviceId={}", deviceId);
                return;
            }

            JSONObject payload = JSONUtil.parseObj(payloadStr);
            String channelId = payload.getStr("channel_id");
            JSONObject signal = payload.getJSONObject("signal");

            if (signal == null) {
                log.warn("[DEVICE_MEDIA_CTRL] payload 缺少 signal 字段，deviceId={}", deviceId);
                return;
            }

            String type = signal.getStr("type");
            if (type == null || type.isBlank()) {
                log.warn("[DEVICE_MEDIA_CTRL] signal 缺少 type 字段，deviceId={}", deviceId);
                return;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> signalPayload = signal.toBean(Map.class);

            WebRTCToMessage toFrontend = WebRTCToMessage.builder()
                    .type(type)
                    .from(deviceId)
                    .channelId(channelId)
                    .payload(signalPayload)
                    .build();

            String toFrontendJson = JSONUtil.toJsonStr(toFrontend);
            signalingSessionManager.sendText(deviceId, toFrontendJson);

            log.info("[DEVICE_MEDIA_CTRL] 已转发设备 {} 的 {} 信令给前端, channelId={}", deviceId, type, channelId);
        } catch (Exception e) {
            log.error("[DEVICE_MEDIA_CTRL] 处理异常: {}", e.getMessage(), e);
        }
    }
}
