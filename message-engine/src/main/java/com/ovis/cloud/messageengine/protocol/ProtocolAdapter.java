package com.ovis.cloud.messageengine.protocol;

import com.ovis.cloud.messageengine.model.CommandResult;
import com.ovis.cloud.messageengine.model.DeviceCommand;
import model.constants.ProtocolType;


public interface ProtocolAdapter {


    ProtocolType supportedProtocol();

    /**
     * 向设备发送指令
     *
     * @param command 设备指令
     * @return 指令执行结果
     */
    CommandResult sendCommand(DeviceCommand command);

    /**
     * 适配器是否可用（例如 MQTT Broker 是否已连接）
     */
    boolean isAvailable();
}

