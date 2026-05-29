package com.ovis.cloud.equipment.service.control;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Service
public class EquipmentControlServiceE implements EquipmentControlServiceI {

    @Override
    @Async("devicePushExecutor")
    public CompletableFuture<String> getDeviceInfo() {
        String result = "设备信息: " + System.currentTimeMillis();
        return CompletableFuture.completedFuture(result);
    }
}


