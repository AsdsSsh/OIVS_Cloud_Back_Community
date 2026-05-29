package com.ovis.cloud.equipment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

@ComponentScan(basePackages = {"com.ovis.cloud.equipment", "config"})
@SpringBootApplication
public class CoreEquipmentApplication {
    public static void main(String[] args) {
        SpringApplication.run(CoreEquipmentApplication.class, args);
    }
}
