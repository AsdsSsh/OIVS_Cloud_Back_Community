package com.ovis.cloud.equipment.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "装备实例统计信息")
public class EquipmentInstanceStatsVO {
    @Schema(description = "实例总数")
    private Long total;
    @Schema(description = "在线实例数量")
    private Long online;
    @Schema(description = "离线实例数量")
    private Long offline;
    @Schema(description = "告警实例数量")
    private Long warning;
    @Schema(description = "错误实例数量")
    private Long error;
    @Schema(description = "今日新增实例数量")
    private Long todayAdded;
}

