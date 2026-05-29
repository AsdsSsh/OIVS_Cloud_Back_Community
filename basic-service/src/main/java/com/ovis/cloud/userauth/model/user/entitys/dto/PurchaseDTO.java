package com.ovis.cloud.userauth.model.user.entitys.dto;

import model.enums.PaymentEnum;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 购买请求 DTO
 */
@Schema(description = "套餐购买请求")
public record PurchaseDTO(
        @Schema(description = "主账号租户ID", requiredMode = Schema.RequiredMode.REQUIRED, example = "abc123")
        String tenantId,
        @Schema(description = "购买的套餐类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PERSONAL_SMALL")
        PaymentEnum paymentEnum
) {}
