package com.ovis.cloud.messageengine.model.enums;


import lombok.Getter;

@Getter
public enum SubscribeResultEnum {

    /**
     * @param registered device_id 已存在且无活跃连接，标记在线
     * @param auto_registered device_id 不存在，云端自动创建实例并绑定 template_id
     * @param rejected device_id 已被另一连接占用，拒绝（reason 填写如 `device_id_conflict`
     */
    registered("registered"),
    auto_registered("auto_registered"),
    rejected("rejected");


    private final String result;


    SubscribeResultEnum(String result) {
        this.result = result;
    }
}
