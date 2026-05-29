package com.ovis.cloud.userauth.service.purchase;

import com.ovis.cloud.userauth.model.user.entitys.dto.PurchaseDTO;
import com.ovis.cloud.userauth.model.user.entitys.vo.PurchaseVO;
import model.statics.Result;

public interface PurchaseServiceI {

    /**
     * 主账号购买套餐：分配独立 Schema 并初始化业务表
     */
    Result<PurchaseVO> purchase(PurchaseDTO purchaseDTO);
}
