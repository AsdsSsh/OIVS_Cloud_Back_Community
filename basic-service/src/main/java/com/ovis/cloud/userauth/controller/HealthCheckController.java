package com.ovis.cloud.userauth.controller;


import model.statics.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@Tag(name = "健康检查", description = "用户认证服务健康检查接口")
@RestController
@RequestMapping("/auth")
public class HealthCheckController {


    @Operation(summary = "健康检查", description = "检查用户认证服务是否存活")
    @RequestMapping("/health")
    public Result<String> healthCheck() {
        return new Result<String>().success(LocalDateTime.now().toString() + " - User Authentication Service is alive");
    }
}
