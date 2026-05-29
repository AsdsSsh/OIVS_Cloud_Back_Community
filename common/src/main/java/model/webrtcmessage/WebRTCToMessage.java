package model.webrtcmessage;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;


@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WebRTCToMessage {

    private String type;
    private String from;
    /** WebRTC 通道 ID，如 "cyberdog_main"、"front_cam" */
    private String channelId;
    private Map<String, Object> payload;
}
