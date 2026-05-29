package model.constants;


import lombok.Getter;

@Getter
public enum GlobalMessageEnum {

    SERVER_ERROR("SERVER_ERROR" , "服务器发生了断言错误"),
    UNSUPPORTED_TYPE("UNSUPPORTED_TYPE" , "不支持的类型"),
    ARGUMENT_LACK("ARGUMENT_LACK" , "参数缺失");

    private final String statusCode;
    private final String statusMessage;

    GlobalMessageEnum(String statusCode, String statusMessage) {
        this.statusCode = statusCode;
        this.statusMessage = statusMessage;
    }
}
