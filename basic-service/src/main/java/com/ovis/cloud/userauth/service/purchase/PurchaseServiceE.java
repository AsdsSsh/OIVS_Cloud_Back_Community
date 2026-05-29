package com.ovis.cloud.userauth.service.purchase;

import com.ovis.cloud.userauth.mapper.AuthMapper;
import com.ovis.cloud.userauth.model.enums.PaymentVersionEnum;
import com.ovis.cloud.userauth.model.enums.UserAuthMessageEnum;
import com.ovis.cloud.userauth.model.user.entitys.dao.UserTenantDAO;
import model.enums.PaymentEnum;
import com.ovis.cloud.userauth.model.user.entitys.dto.PurchaseDTO;
import com.ovis.cloud.userauth.model.user.entitys.vo.PurchaseVO;
import com.ovis.cloud.userauth.model.user.type.UserEnum;
import com.ovis.cloud.userauth.service.schema.TenantNotifyService;
import com.ovis.cloud.userauth.service.schema.TenantSchemaService;
import model.statics.Result;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseServiceE implements PurchaseServiceI {

    private final AuthMapper authMapper;
    private final TenantSchemaService tenantSchemaService;
    private final TenantNotifyService tenantNotifyService;

    public PurchaseServiceE(AuthMapper authMapper, TenantSchemaService tenantSchemaService,
                            TenantNotifyService tenantNotifyService) {
        this.authMapper = authMapper;
        this.tenantSchemaService = tenantSchemaService;
        this.tenantNotifyService = tenantNotifyService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<PurchaseVO> purchase(PurchaseDTO dto) {

        UserTenantDAO tenant = authMapper.getUserTenantById(dto.tenantId());
        if (tenant == null) {
            return new Result<PurchaseVO>().error(UserAuthMessageEnum.TENANT_NOT_FOUND.getMessage());
        }


        String userType = tenant.getUserType();
        // 只有主账号（企业主账号和个人主账号）才能购买，子账号不允许购买
        if (!UserEnum.TENANT_MAIN_ENTERPRISE.getDbType().equals(userType)
                && !UserEnum.TENANT_MAIN_PERSONAL.getDbType().equals(userType)) {
            return new Result<PurchaseVO>().error(UserAuthMessageEnum.ONLY_MAIN_ACCOUNT_CAN_PURCHASE.getMessage());
        }
        // TODO 这里的已购买的逻辑后续需要更改
        if (tenant.getSchemaName() != null && !tenant.getSchemaName().isBlank()) {
            return new Result<PurchaseVO>().error(UserAuthMessageEnum.ALREADY_PURCHASED.getMessage()
                    + "，Schema 已分配: " + tenant.getSchemaName());
        }

        if (dto.paymentEnum() == null || dto.paymentEnum() == PaymentEnum.UN_PAYED) {
            return new Result<PurchaseVO>().error(UserAuthMessageEnum.PAYMENT_TYPE_REQUIRED.getMessage());
        }

        String schemaName = TenantSchemaService.buildSchemaName(dto.tenantId());
        if (tenantSchemaService.schemaExists(schemaName)) {
            return new Result<PurchaseVO>().error(UserAuthMessageEnum.SCHEMA_ALREADY_EXISTS.getMessage());
        }
        // 创建新的Schema
        tenantSchemaService.createAndInitSchema(schemaName);
        // TODO 这里的转换有问题，后续再改
        String paymentVersion = switch (dto.paymentEnum()) {
            case PERSONAL_SMALL , PERSONAL_MEDIUM , PERSONAL_LARGE -> PaymentVersionEnum.PERSONAL.getValue();
            case ENTERPRISE_LARGE , ENTERPRISE_MEDIUM , ENTERPRISE_SMALL -> PaymentVersionEnum.MIDDLE.getValue();
            case ENTERPRISE_CUSTOM , PERSONAL_CUSTOM ->  PaymentVersionEnum.CUSTOM.getValue();
            default -> null;
        };
        authMapper.updateTenantPayment(dto.tenantId(), dto.paymentEnum().getPaymentType(), schemaName , paymentVersion);

        // 租户购买成功，通知 message-engine 订阅该租户的 MQTT Topic
        tenantNotifyService.notifyTenantSubscribe(dto.tenantId());

        PurchaseVO vo = PurchaseVO.builder()
                .tenantId(dto.tenantId())
                .schemaName(schemaName)
                .paymentStatus(dto.paymentEnum().getPaymentType())
                .message(UserAuthMessageEnum.PURCHASE_SUCCESS.getMessage()
                        + "，Schema [" + schemaName + "] 已创建并初始化")
                .build();

        return new Result<PurchaseVO>().success(vo);
    }
}
