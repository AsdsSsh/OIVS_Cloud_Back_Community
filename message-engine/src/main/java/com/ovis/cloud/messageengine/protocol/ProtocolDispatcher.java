package com.ovis.cloud.messageengine.protocol;

import com.ovis.cloud.messageengine.model.CommandResult;
import com.ovis.cloud.messageengine.model.DeviceCommand;
import model.constants.ProtocolType;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 协议分发器
 * 根据指令中的 protocol 字段，将指令路由到对应的 ProtocolAdapter
 * 默认使用 MQTT
 */
@Slf4j
@Component
public class ProtocolDispatcher {

    private final List<ProtocolAdapter> adapters;
    //针对枚举类型优化的 Map 实现
    private final Map<ProtocolType, ProtocolAdapter> adapterMap = new EnumMap<>(ProtocolType.class);


    // 这里Spring会自动注入所有实现ProtocolAdapter的Bean
    public ProtocolDispatcher(List<ProtocolAdapter> adapters) {
        this.adapters = adapters;
    }

    // 初始化方法
    @PostConstruct
    public void init() {
        for (ProtocolAdapter adapter : adapters) {
            adapterMap.put(adapter.supportedProtocol(), adapter);
            log.info("注册协议适配器: {}", adapter.supportedProtocol());
        }
        log.info("协议分发器初始化完成，已注册 {} 个适配器: {}", adapterMap.size(), adapterMap.keySet());
    }

    /**
     * 根据协议类型分发指令
     */
    public CommandResult dispatch(DeviceCommand command) {
        ProtocolType protocol = command.getProtocol();
        if (protocol == null) {
            log.warn("指令 {} 未指定协议类型，默认使用 MQTT", command.getCommandId());
            protocol = ProtocolType.MQTT;
        }

        ProtocolAdapter adapter = adapterMap.get(protocol);
        if (adapter == null) {
            log.error("不支持的协议类型: {}, commandId={}", protocol, command.getCommandId());
            return CommandResult.builder()
                    .commandId(command.getCommandId())
                    .deviceId(command.getDeviceId())
                    .success(false)
                    .protocol(protocol)
                    .message("不支持的协议类型: " + protocol)
                    .timestamp(System.currentTimeMillis())
                    .tenantId(command.getTenantId())
                    .build();
        }

        if (!adapter.isAvailable()) {
            log.warn("协议适配器 {} 当前不可用, commandId={}", protocol, command.getCommandId());
            return CommandResult.builder()
                    .commandId(command.getCommandId())
                    .deviceId(command.getDeviceId())
                    .success(false)
                    .protocol(protocol)
                    .message("协议适配器 " + protocol + " 当前不可用")
                    .timestamp(System.currentTimeMillis())
                    .tenantId(command.getTenantId())
                    .build();
        }

        return adapter.sendCommand(command);
    }
}

