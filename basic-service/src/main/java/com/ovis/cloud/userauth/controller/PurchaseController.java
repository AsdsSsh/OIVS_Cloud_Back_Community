package com.ovis.cloud.userauth.controller;

import com.ovis.cloud.userauth.model.enums.UserAuthMessageEnum;
import com.ovis.cloud.userauth.model.user.entitys.dto.PurchaseDTO;
import com.ovis.cloud.userauth.model.user.entitys.vo.PurchaseVO;
import com.ovis.cloud.userauth.service.purchase.PurchaseServiceI;
import model.constants.GlobalMessageEnum;
import model.statics.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "套餐购买", description = "租户套餐购买与 Schema 分配接口")
@RestController
@RequestMapping("/auth/setmeal")
public class PurchaseController {

    private final PurchaseServiceI purchaseService;

    public PurchaseController(PurchaseServiceI purchaseService) {
        this.purchaseService = purchaseService;
    }



    @Operation(summary = "购买套餐", description = "租户购买套餐，系统为其分配独立 Schema")
    @PostMapping("/purchase")
    public Result<PurchaseVO> purchase(@RequestBody PurchaseDTO purchaseDTO) {
        if (purchaseDTO.tenantId() == null || purchaseDTO.tenantId().isBlank()) {
            return new Result<PurchaseVO>().error(GlobalMessageEnum.ARGUMENT_LACK.getStatusMessage());
        }
        if (purchaseDTO.paymentEnum() == null) {
            return new Result<PurchaseVO>().error(UserAuthMessageEnum.PAYMENT_TYPE_REQUIRED.getMessage());
        }
        return purchaseService.purchase(purchaseDTO);
    }
}
