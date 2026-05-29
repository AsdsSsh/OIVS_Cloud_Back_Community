package com.ovis.cloud.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;


// 该服务已由network-gateway-go替代 2026.05.27
@SpringBootApplication(
        scanBasePackages = {"com.ovis.cloud.gateway", "config"},
        exclude = {
                DataSourceAutoConfiguration.class,
                DataSourceTransactionManagerAutoConfiguration.class
        }
)
public class NetworkGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(NetworkGatewayApplication.class, args);
    }
}
