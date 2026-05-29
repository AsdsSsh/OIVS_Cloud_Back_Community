package model.enums;


import lombok.Getter;

@Getter
public enum MQTTMesTypeEnum {


    control_switch("control_switch" , "控制切换信令" ),
    move_cmd("move_cmd" , "运控指令"),
    task_ctrl("task_ctrl" , "任务控制"),
    media_ctrl("media_ctrl" , "媒体通道控制"),
    frpc_ctrl("frpc_ctrl" , "端口转发控制"),
    state_query("state_query" , "状态查询"),
    param_update("param_update" , "参数下发"),
    heartbeat_ack("heartbeat_ack" , "心跳确认");



    private final String value;
    private final String description;
    MQTTMesTypeEnum(String value , String description) {
        this.value = value;
        this.description = description;
    }


}
