package com.ovis.cloud.messageengine.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 运控指令全链路性能统计（低侵入、零依赖）。
 * <p>
 * 四段耗时定义：
 * <pre>
 *   wsReceiveMs      streamProduceMs   streamConsumeMs   mqttPublishMs
 *       │                  │                │                 │
 *       ├── 本地处理 ──────┤                │                 │
 *                          ├── Redis中转 ───┤                 │
 *                                           ├── DE处理+MQTT ──┤
 *       └──────────────── E2E 总时间 ────────────────────────┘
 * </pre>
 */
@Slf4j
@Component
public class MoveCommandMetrics {

    /** 环形缓冲区容量（最近 N 条） */
    private static final int RING_SIZE = 4096;

    // ---- 五组环形数组：e2e / localProcess / streamTransit / deProcess / mqttLeg(兼容旧) ----
    private final long[] e2eBuf            = new long[RING_SIZE];
    private final long[] localProcessBuf   = new long[RING_SIZE]; // 本地处理：wsReceive→streamProduce
    private final long[] streamTransitBuf  = new long[RING_SIZE]; // Redis中转：streamProduce→streamConsume
    private final long[] deProcessBuf      = new long[RING_SIZE]; // DE处理+MQTT：streamConsume→mqttPublish
    // 兼容旧三段统计（仅在streamProduceMs缺失时使用）
    private final long[] transitBuf        = new long[RING_SIZE]; // WS→消费（旧）
    private final long[] mqttBuf           = new long[RING_SIZE]; // 消费→发布（旧）

    /** 总写入位置（取模后为环形索引） */
    private final AtomicInteger pos = new AtomicInteger(0);

    /** 区间计数器：上次打印后新写入了多少条 */
    private final AtomicInteger intervalCount = new AtomicInteger(0);

    /** 总计数（只增不减，用于判断缓冲区是否写满过） */
    private final AtomicLong totalCount = new AtomicLong(0);

    /** 记录了 streamProduceMs 的条数（用于判断是否有完整四段数据） */
    private final AtomicLong fullSegCount = new AtomicLong(0);

    // ==================== 写入 ====================

    /**
     * 记录一条指令的各阶段耗时（四段完整版）。
     *
     * @param wsReceiveMs      收到 WS 二进制帧的时刻 (epoch ms)
     * @param streamProduceMs  调用 Redis XADD 前的时刻 (epoch ms)
     * @param streamConsumeMs  message-engine 从 Stream 读到消息的时刻 (epoch ms)
     * @param mqttPublishMs    MQTT publish 完成的时刻 (epoch ms)
     */
    public void record(long wsReceiveMs, long streamProduceMs, long streamConsumeMs, long mqttPublishMs) {
        long e2e            = mqttPublishMs  - wsReceiveMs;
        long localProcess   = streamProduceMs - wsReceiveMs;
        long streamTransit  = streamConsumeMs - streamProduceMs;
        long deProcess      = mqttPublishMs   - streamConsumeMs;
        // 兼容旧段
        long transitLeg     = streamConsumeMs - wsReceiveMs;
        long mqttLeg        = mqttPublishMs   - streamConsumeMs;

        int idx = Math.floorMod(pos.getAndIncrement(), RING_SIZE);
        e2eBuf[idx]           = e2e;
        localProcessBuf[idx]  = localProcess;
        streamTransitBuf[idx] = streamTransit;
        deProcessBuf[idx]     = deProcess;
        transitBuf[idx]       = transitLeg;
        mqttBuf[idx]          = mqttLeg;

        totalCount.incrementAndGet();
        intervalCount.incrementAndGet();
        fullSegCount.incrementAndGet();

        log.debug("[Perf] e2e={}ms  local={}ms  redisTransit={}ms  de={}ms",
                e2e, localProcess, streamTransit, deProcess);
    }

    /**
     * 兼容旧三段调用（无 streamProduceMs）。
     */
    public void record(long wsReceiveMs, long streamConsumeMs, long mqttPublishMs) {
        long e2e        = mqttPublishMs  - wsReceiveMs;
        long transitLeg = streamConsumeMs - wsReceiveMs;
        long mqttLeg    = mqttPublishMs   - streamConsumeMs;

        int idx = Math.floorMod(pos.getAndIncrement(), RING_SIZE);
        e2eBuf[idx]           = e2e;
        transitBuf[idx]       = transitLeg;
        mqttBuf[idx]          = mqttLeg;
        // 四段数据置 0 表示无效
        localProcessBuf[idx]  = 0;
        streamTransitBuf[idx] = 0;
        deProcessBuf[idx]     = 0;

        totalCount.incrementAndGet();
        intervalCount.incrementAndGet();

        log.debug("[Perf] e2e={}ms  transit={}ms  mqtt={}ms", e2e, transitLeg, mqttLeg);
    }

    // ==================== 定时摘要 ====================

    /** 每 30 秒输出一次区间摘要（INFO 级别） */
    @Scheduled(fixedRate = 30_000, initialDelay = 30_000)
    public void logSummary() {
        int count = intervalCount.getAndSet(0);
        if (count == 0) return;

        long total = totalCount.get();
        int sampleSize = (int) Math.min(total, RING_SIZE);
        long fullSeg = fullSegCount.get();

        long[] e2eSample = copyAndSort(e2eBuf, sampleSize);
        log.info("[Perf MoveCmd] -------- 最近 {} 条统计（本轮新增 {}） --------", sampleSize, count);
        logLine("  E2E  (WS→MQTT)", e2eSample);

        if (fullSeg > 0) {
            int fSize = (int) Math.min(fullSeg, RING_SIZE);
            logLine("  本地处理 (WS收帧→Redis写入)", copyAndSort(localProcessBuf, fSize));
            logLine("  Redis中转(写入→消费)",        copyAndSort(streamTransitBuf, fSize));
            logLine("  DE处理  (消费→MQTT发布)",     copyAndSort(deProcessBuf, fSize));
        } else {
            logLine("  中转(WS→消费)",     copyAndSort(transitBuf, sampleSize));
            logLine("  MQTT (消费→发布)",  copyAndSort(mqttBuf, sampleSize));
        }
    }

    // ==================== 快照（REST 用） ====================

    /** 返回当前统计快照 */
    public String snapshot() {
        long total = totalCount.get();
        if (total == 0) return "no data";

        int sampleSize = (int) Math.min(total, RING_SIZE);
        long fullSeg = fullSegCount.get();

        long[] e2eSample = copyAndSort(e2eBuf, sampleSize);

        if (fullSeg > 0) {
            int fSize = (int) Math.min(fullSeg, RING_SIZE);
            return String.format(
                    "samples=%d | E2E %s | 本地处理 %s | Redis中转 %s | DE处理 %s",
                    sampleSize,
                    fmtLine(e2eSample),
                    fmtLine(copyAndSort(localProcessBuf, fSize)),
                    fmtLine(copyAndSort(streamTransitBuf, fSize)),
                    fmtLine(copyAndSort(deProcessBuf, fSize)));
        } else {
            long[] transitSample = copyAndSort(transitBuf, sampleSize);
            long[] mqttSample    = copyAndSort(mqttBuf,  sampleSize);
            return String.format(
                    "samples=%d | E2E %s | 中转 %s | MQTT %s",
                    sampleSize,
                    fmtLine(e2eSample),
                    fmtLine(transitSample),
                    fmtLine(mqttSample));
        }
    }

    // ==================== 内部工具 ====================

    private long[] copyAndSort(long[] ring, int size) {
        long[] copy = new long[size];
        int head = Math.floorMod(pos.get() - size, RING_SIZE);
        for (int i = 0; i < size; i++) {
            copy[i] = ring[Math.floorMod(head + i, RING_SIZE)];
        }
        Arrays.sort(copy);
        return copy;
    }

    private void logLine(String label, long[] sorted) {
        log.info("{} → avg={}ms  min={}ms  max={}ms  p95={}ms  p99={}ms",
                label,
                String.format("%.1f", avg(sorted)),
                sorted[0],
                sorted[sorted.length - 1],
                percentile(sorted, 0.95),
                percentile(sorted, 0.99));
    }

    private String fmtLine(long[] sorted) {
        return String.format("avg=%.1f min=%d max=%d p95=%d p99=%d",
                avg(sorted), sorted[0], sorted[sorted.length - 1],
                percentile(sorted, 0.95), percentile(sorted, 0.99));
    }

    private double avg(long[] sorted) {
        long sum = 0;
        for (long v : sorted) sum += v;
        return (double) sum / sorted.length;
    }

    private long percentile(long[] sorted, double p) {
        int idx = (int) Math.ceil(p * sorted.length) - 1;
        return sorted[Math.max(0, idx)];
    }
}

