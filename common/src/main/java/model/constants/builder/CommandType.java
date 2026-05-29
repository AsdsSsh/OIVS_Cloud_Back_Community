package model.constants.builder;


import lombok.Getter;


/*
 *@description: 用于MQTTTopicBuilder
 */
@Getter
public enum CommandType {
    UP_SUBSCRIBE("subscribe" , 1),
    DOWN_CLOUD_DEVICE("down" , 1),
    UP_GENERAL_DATA("up" , 1),
    UP_HEARTBEAT("heartbeat" , 1),
    UP_STATE("state" , 1);


    private final String commandType;
    private final Integer defaultQos;

    CommandType(String commandType , Integer defaultQos) {
        this.commandType = commandType;
        this.defaultQos = defaultQos;
    }

}
