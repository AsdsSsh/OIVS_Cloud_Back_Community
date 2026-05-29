package com.ovis.cloud.pathplanning.remote.stream;


import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class RedisStreamConsumerService {



    private static final ObjectMapper MAPPER = new ObjectMapper();

    public final StringRedisTemplate redisTemplate;

    public RedisStreamConsumerService(
            @Qualifier("defaultStringRedisTemplate") StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }




    /**
     * 把上行的设备数据存到 Redis 中。
     */
    public void saveMessageToRedis(String deviceId , String json) {
        if (deviceId == null || deviceId.isBlank()) {
            log.warn("[PathPlan] 忽略设备状态入库，deviceId 为空");
            return;
        }
        if (json == null || json.isBlank()) {
            log.warn("[PathPlan] 忽略设备状态入库，payload 为空 deviceId={}", deviceId);
            return;
        }
        log.info("[PathPlan] 收到设备数据上报 deviceId={}，准备写入 Redis", deviceId);
        try {
            JsonNode root = MAPPER.readTree(json);
            JsonNode payloadNode = root.get("payload");

            if (payloadNode == null) {
                log.warn("[PathPlan] JSON 中不存在 payload 字段，deviceId={}", deviceId);
                return;
            }

            String payloadValue = MAPPER.writeValueAsString(payloadNode);
            redisTemplate.opsForHash().put("deviceState", deviceId, payloadValue);
            log.info("[PathPlan] 设备状态写入 Redis 成功 deviceId={}, payload={}", deviceId, payloadValue);
        } catch (Exception e) {
            log.error("[PathPlan] 解析 JSON 或写入 Redis 失败 deviceId={}, json={}", deviceId, json, e);
        }
    }
}
