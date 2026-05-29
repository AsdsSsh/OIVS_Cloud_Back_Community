package com.ovis.cloud.equipment.service.control;

import java.util.concurrent.CompletableFuture;

public interface EquipmentControlServiceI {
    CompletableFuture<String> getDeviceInfo();
}
