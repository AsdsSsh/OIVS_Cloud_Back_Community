package com.ovis.cloud.equipment.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * core-equipment 侧运控指令性能统计（低侵入、零依赖）。
 * <p>
 * CE 处于链路的发送端，可观测两段耗时：
 * <pre>
 *   wsReceiveMs          streamProduceMs
 *       │                     │
 *       ├── CE内部处理 ────────┤
 *       │   (WS收帧→decode→   │
 *       │    MoveCmd映射→      │
 *       │    Redis XADD)       │
 *       │                     │
 *       └── 本地可测段 ────────┘
 *
 *   Redis中转 / DE处理 / MQTT发布 由 message-engine 的 MoveCommandMetrics 记录。
 * </pre>
 *
 * 统计指标：
 * <ul>
 *   <li>CE内部处理时间：wsReceiveMs → streamProduceMs</li>
 *   <li>每秒指令吞吐量（每30秒区间内平均 tps）</li>
 * </ul>
 */
@Slf4j
@Component
public class MoveCommandMetrics {

    /** 环形缓冲区容量（最近 N 条） */
    private static final int RING_SIZE = 4096;

    /** CE内部处理耗时环形缓冲 (ms) */
    private final long[] ceProcessBuf = new long[RING_SIZE];

    /** 总写入位置（取模后为环形索引） */
    private final AtomicInteger pos = new AtomicInteger(0);

    /** 区间计数器：上次打印后新写入了多少条 */
    private final AtomicInteger intervalCount = new AtomicInteger(0);

    /** 总计数（只增不减） */
    private final AtomicLong totalCount = new AtomicLong(0);

    // ==================== 写入 ====================

    /**
     * 记录一条运控指令的 CE 侧耗时。
     *
     * @param wsReceiveMs     WebSocket 收到二进制帧的时刻 (epoch ms)
     * @param streamProduceMs 调用 Redis XADD 完成后的时刻 (epoch ms)
     */
    public void record(long wsReceiveMs, long streamProduceMs) {
        long ceProcess = streamProduceMs - wsReceiveMs;

        int idx = Math.floorMod(pos.getAndIncrement(), RING_SIZE);
        ceProcessBuf[idx] = ceProcess;

        totalCount.incrementAndGet();
        intervalCount.incrementAndGet();

        log.debug("[CE Perf] ceProcess={}ms", ceProcess);
    }

    // ==================== 定时摘要 ====================

    /** 每 30 秒输出一次区间摘要 */
    @Scheduled(fixedRate = 30_000, initialDelay = 30_000)
    public void logSummary() {
        int count = intervalCount.getAndSet(0);
        if (count == 0) return;

        long total = totalCount.get();
        int sampleSize = (int) Math.min(total, RING_SIZE);
        long[] ceProcessSample = copyAndSort(ceProcessBuf, sampleSize);

        double tps = count / 30.0;
        log.info("[Perf CE MoveCmd] -------- 最近 {} 条统计（本轮新增 {}，avg tps={}) --------",
                sampleSize, count, String.format("%.1f", tps));
        logLine("  CE内部处理 (WS收帧→Redis写入)", ceProcessSample);
    }

    // ==================== 快照（REST 用） ====================

    /** 返回当前统计快照 */
    public String snapshot() {
        long total = totalCount.get();
        if (total == 0) return "no data";

        int sampleSize = (int) Math.min(total, RING_SIZE);
        long[] ceProcessSample = copyAndSort(ceProcessBuf, sampleSize);

        return String.format(
                "samples=%d | CE内部处理 %s",
                sampleSize,
                fmtLine(ceProcessSample));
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

