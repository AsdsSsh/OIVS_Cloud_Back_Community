package model.mqtt.message;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;



@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WebRTCMessageDownLink {

    // 在信令传输的时候固定为media_ctrl
    private String msg_type;
    private String msg_version;
    private String device_id;
    private Integer timestamp_ms;
    private String action;
    private String protocol;
    private String channel_id;
    // Json字符串
    private String signal_json;
}
