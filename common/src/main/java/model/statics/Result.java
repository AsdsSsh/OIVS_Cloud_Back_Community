package model.statics;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Result<T> {
    private Integer state;//响应码，200 代表成功;
    private String description;  //响应信息 描述字符串
    private T receive; //返回的数据

    //增删改 成功响应
    public Result<T> success(){
        return new Result<T>(200,"success",null);
    }
    //查询 成功响应
    public Result<T> success(T data){
        return new Result<T>(200,"success",data);
    }
    //失败响应
    public Result<T> error(String msg){
        return new Result(400,msg,"CLIENT_OPERATION_ERROR");
    }
    //令牌过期
    public Result<T> unAuth(String msg){return  new Result(401,"Authorization invalid.",msg);}

    public Result<T> serverError(String description){return new Result(500,description, "SERVER_INTERNAL_ERROR");}

}
