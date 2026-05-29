package com.ovis.cloud.gateway.controller;

import model.statics.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@Tag(name = "网关健康检查", description = "网关服务健康检查接口")
@RestController
@RequestMapping("/network-gateway")
public class HealthController {

    public HealthController() {
    }

    @Operation(summary = "健康检查", description = "检查网关服务是否存活")
    @GetMapping("/health")
    public Result<String> healthCheck() {
        return new Result<String>().success(LocalDateTime.now().toString());
    }
}
