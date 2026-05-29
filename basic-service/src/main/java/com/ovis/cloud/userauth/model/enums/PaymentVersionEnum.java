package com.ovis.cloud.userauth.model.enums;


import lombok.Getter;

@Getter
public enum PaymentVersionEnum {

    SMALL("SMALL" , "低价格"),
    MIDDLE("MIDDLE" , "中价格"),
    LARGE("LAGRE" , "高价格"),
    CUSTOM("CUSTOM" , "定制版"),
    PERSONAL("PERSONAL" , "个人版");


    private final String value;
    private final String description;

    PaymentVersionEnum(String value, String description) {
        this.value = value;
        this.description = description;
    }
}
