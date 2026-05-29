package com.ovis.cloud.pathplanning;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * Path Planning
 * 接受算法规划结果，处理后通过中间件Redis Stream异步发送给message-engine，同时对于必要的数据进行持久化。
 */
@ComponentScan(basePackages = {"com.ovis.cloud.pathplanning", "config"})
@SpringBootApplication
public class PathPlanningApplication {
    public static void main(String[] args) {
        SpringApplication.run(PathPlanningApplication.class, args);
    }
}

