package model.constants.builder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/**
 * TODO 形成MQTT 云端逻辑文档
 */
public final class MQTTTopicBuilder {

    /** Topic 路径前缀 */
    private static final String PREFIX = "/oivs";


    /**
     * 构建单个 MQTT Topic
     * UP_SUBSCRIBE: /oivs/{tenantId}/up  —— 租户级上行注册 Topic，需要为每个租户分别订阅
     * 其他类型:     /oivs/{tenantId}/{deviceId}/{commandType}
     */
    public static String buildTopic(String tenantId, String deviceId, CommandType commandType) {
        return switch (commandType) {
            case UP_SUBSCRIBE -> String.format("%s/%s/%s/up", PREFIX,  tenantId, "+");
            default -> String.format("%s/%s/%s/%s", PREFIX, tenantId, deviceId, commandType.getCommandType());
        };
    }

    /**
     * 构建某台设备需要订阅的所有上行 Topic 列表
     * 包含: UP_GENERAL_DATA / UP_HEARTBEAT / UP_STATE
     * 不含: UP_SUBSCRIBE（全局固定 Topic）/ DOWN_CLOUD_DEVICE（下行，不订阅）
     *
     * @return CommandType → topic 的有序映射，方便调用方按类型注册不同 handler
     */
    public static Map<CommandType, String> buildAllSubscribeTopics(String tenantId, String deviceId) {
        Map<CommandType, String> topics = new LinkedHashMap<>();
        for (CommandType type : CommandType.values()) {
            // 跳过特殊的全局订阅 Topic 和下行 Topic
            if (type == CommandType.UP_SUBSCRIBE || type == CommandType.DOWN_CLOUD_DEVICE) {
                continue;
            }
            topics.put(type, buildTopic(tenantId, deviceId, type));
        }
        return topics;
    }

    /**
     * 仅返回 Topic 字符串列表（不含 CommandType 映射）
     */
    public static List<String> buildAllSubscribeTopicList(String tenantId, String deviceId) {
        return new ArrayList<>(buildAllSubscribeTopics(tenantId, deviceId).values());
    }

    // ==================== Topic 解析工具 ====================
    // Topic 格式: /oivs/{tenantId}/{deviceId}/{commandType}

    /**
     * 从 Topic 路径中提取 tenantId（第 2 段）
     */
    public static String extractTenantId(String topic) {
        String[] parts = topic.split("/");
        // parts: ["", "oivs", tenantId, deviceId, commandType]
        return parts.length >= 4 ? parts[2] : "unknown";
    }

    /**
     * 从 Topic 路径中提取 deviceId（第 3 段）
     */
    public static String extractDeviceId(String topic) {
        String[] parts = topic.split("/");
        return parts.length >= 5 ? parts[3] : "unknown";
    }

    /**
     * 从 Topic 路径中提取 commandType 后缀（第 4 段）
     */
    public static String extractCommandSuffix(String topic) {
        String[] parts = topic.split("/");
        return parts.length >= 5 ? parts[4] : "unknown";
    }

    // 禁止创建实例，只用于封装静态方法
    private MQTTTopicBuilder() {
    }

}
