package com.ovis.cloud.equipment.model.vo;

import model.constants.ProtocolType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "装备实例响应")
public class EquipmentInstanceVO {
    @Schema(description = "实例ID")
    private String id;
    @Schema(description = "实例名称")
    private String name;
    @Schema(description = "关联的模板ID")
    private String templateId;
    @Schema(description = "模板名称（用于显示）")
    private String templateName;
    @Schema(description = "设备类型（用于展示/搜索）")
    private String type;
    @Schema(description = "描述")
    private String description;
    @Schema(description = "协议类型（枚举列表，支持多选）", example = "[\"mqtt\",\"http\"]")
    private List<ProtocolType> protocol;
    @Schema(description = "设备状态：online / offline / warning / error")
    private String status;
    @Schema(description = "设备图片URL")
    private String image;
    @Schema(description = "数据模型（JSON）")
    private String dataModel;
    @Schema(description = "当前设备数据（JSON）")
    private String currentData;
    @Schema(description = "位置信息（JSON，含latitude/longitude/address）")
    private String location;
    @Schema(description = "设备标签（JSON数组）", example = "[\"测试\",\"运行\"]")
    private String tags;
    @Schema(description = "所属租户ID")
    private String tenantId;
    @Schema(description = "实时在线状态（来自Redis心跳检测，true=在线，false=离线）")
    private Boolean online;
    @Schema(description = "设备摄像头通道ID列表（来自MQTT状态快照上报）", example = "[\"front_cam\",\"cyberdog_main\"]")
    private List<String> mediaCameraChannels;
    @Schema(description = "最后在线时间")
    private String lastOnlineTime;
    @Schema(description = "创建时间")
    private String createdAt;
    @Schema(description = "更新时间")
    private String updatedAt;
}
