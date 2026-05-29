package com.ovis.cloud.userauth.model.user.entitys.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "套餐购买响应")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseVO {
    @Schema(description = "租户ID")
    private String tenantId;
    @Schema(description = "分配的 Schema 名称")
    private String schemaName;
    @Schema(description = "套餐类型")
    private String paymentStatus;
    @Schema(description = "描述信息")
    private String message;
}
