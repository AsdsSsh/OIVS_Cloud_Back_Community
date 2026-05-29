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
@Schema(description = "装备模板响应")
public class EquipmentTemplateVO {
    @Schema(description = "模板ID")
    private String id;
    @Schema(description = "模板名称")
    private String name;
    @Schema(description = "设备类型/分类")
    private String type;
    @Schema(description = "模板描述")
    private String description;
    @Schema(description = "协议类型（枚举列表，支持多选）", example = "[\"mqtt\",\"http\"]")
    private List<ProtocolType> protocol;
    @Schema(description = "模板图片URL")
    private String image;
    @Schema(description = "数据模型（JSON）")
    private String dataModel;
    @Schema(description = "所属租户ID")
    private String tenantId;
    @Schema(description = "创建时间")
    private String createdAt;
    @Schema(description = "更新时间")
    private String updatedAt;
    @Schema(description = "使用该模板的设备数量")
    private Long deviceCount;
    @Schema(description = "该模板下在线设备数量")
    private Long onlineCount;
    @Schema(description = "该模板下离线设备数量")
    private Long offlineCount;
    @Schema(description = "该模板下告警设备数量")
    private Long warningCount;
}
