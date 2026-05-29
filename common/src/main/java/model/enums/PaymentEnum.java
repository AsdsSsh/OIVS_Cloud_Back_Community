package model.enums;


import lombok.Getter;


/**
 * {@code @brief} 支付类型枚举类
 */
@Getter
public enum PaymentEnum {

    UN_PAYED("UN_PAYED" , "未支付"),
    PERSONAL_SMALL("PERSONAL_SMALL" , "个人小"),
    PERSONAL_MEDIUM("PERSONAL_MEDIUM" , "个人中"),
    PERSONAL_LARGE("PERSONAL_LARGE" , "个人大"),
    PERSONAL_CUSTOM("PERSONAL_CUSTOM" , "个人定制"),
    ENTERPRISE_SMALL("ENTERPRISE_SMALL" , "企业小"),
    ENTERPRISE_MEDIUM("ENTERPRISE_MEDIUM" , "企业中"),
    ENTERPRISE_LARGE("ENTERPRISE_LARGE" , "企业大"),
    ENTERPRISE_CUSTOM("ENTERPRISE_CUSTOM" , "企业定制");

    private final String paymentType;
    private final String description;

    PaymentEnum(String paymentType, String description) {
        this.paymentType = paymentType;
        this.description = description;
    }

}
