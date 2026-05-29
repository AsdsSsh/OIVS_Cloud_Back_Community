package model.constants;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 设备通信协议类型枚举
 */
@Getter
public enum ProtocolType {

    MQTT("mqtt", "MQTT 协议"),
    WEBSOCKET("websocket", "WebSocket 协议"),
    HTTP("http", "HTTP 协议");


    private final String code;
    private final String description;

    ProtocolType(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /**
     * JSON 序列化时输出 code（如 "mqtt"）
     */
    @JsonValue
    public String getCode() {
        return code;
    }

    /**
     * JSON 反序列化：根据字符串匹配枚举（忽略大小写）
     */
    @JsonCreator
    public static ProtocolType fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        for (ProtocolType type : values()) {
            if (type.code.equalsIgnoreCase(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("不支持的协议类型: " + code);
    }

    @Override
    public String toString() {
        return code;
    }
}

