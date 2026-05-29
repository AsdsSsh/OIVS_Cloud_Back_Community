package com.ovis.cloud.userauth.service.schema;

import cn.hutool.json.JSONUtil;
import com.ovis.cloud.userauth.mapper.AuthMapper;
import config.RedisStreamConstants;
import config.RedisStreamPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 通过 Redis Stream 将 tenantId 推送到 message-engine
 * 应用启动后  批量推送所有已购买的租户 tenantId
 * 租户购买时  推送单个 tenantId
 */
@Slf4j
@Service
public class TenantNotifyService {

    private final RedisStreamPublisher streamPublisher;
    private final AuthMapper authMapper;

    public TenantNotifyService(RedisStreamPublisher streamPublisher, AuthMapper authMapper) {
        this.streamPublisher = streamPublisher;
        this.authMapper = authMapper;
    }

    /**
     * 应用启动后，将所有已激活（已购买）的租户 tenantId 批量推送到 message-engine
     */
    @EventListener(ApplicationReadyEvent.class)
    public void pushAllTenantsOnStartup() {
        try {
            List<String> tenantIds = authMapper.listActiveTenantIds();
            if (tenantIds == null || tenantIds.isEmpty()) {
                log.info("[TenantNotify] 启动推送: 无已激活租户");
                return;
            }
            String message = JSONUtil.toJsonStr(tenantIds);
            streamPublisher.publish(RedisStreamConstants.STREAM_TENANT_SUBSCRIBE_REQUEST, message);
            log.info("[TenantNotify] 启动推送: 已发送 {} 个租户ID到 message-engine", tenantIds.size());
        } catch (Exception e) {
            log.error("[TenantNotify] 启动推送失败: {}", e.getMessage(), e);
        }
    }

    /**
     * 推送单个 tenantId 到 message-engine
     * 在新租户购买时调用
     *
     * @param tenantId 租户ID
     */
    public void notifyTenantSubscribe(String tenantId) {
        try {
            String message = JSONUtil.toJsonStr(List.of(tenantId));
            streamPublisher.publish(RedisStreamConstants.STREAM_TENANT_SUBSCRIBE_REQUEST, message);
            log.info("[TenantNotify] 已推送租户订阅通知, tenantId={}", tenantId);
        } catch (Exception e) {
            log.error("[TenantNotify] 推送租户订阅通知失败, tenantId={}, error={}", tenantId, e.getMessage(), e);
        }
    }
}
