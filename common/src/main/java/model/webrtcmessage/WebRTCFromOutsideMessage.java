package model.webrtcmessage;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;


// TODO 考虑增加字段指定消息去向(websocket 为去往 手持终端 mqtt 为去)
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WebRTCFromOutsideMessage {

    private String type;
    private String targetId;
    /** WebRTC 通道 ID，如 "cyberdog_main"、"front_cam" 等 */
    private String channelId;
    private Map<String , Object> payload;
}
