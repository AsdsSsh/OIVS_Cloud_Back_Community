package com.ovis.cloud.messageengine.web;

import com.ovis.cloud.messageengine.service.MoveCommandMetrics;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运控链路性能查询端点。
 * <p>
 * GET /perf/move-cmd → 返回当前滑动窗口内的 avg / min / max / p95 / p99
 */
@RestController
public class PerfController {

    private final MoveCommandMetrics metrics;

    public PerfController(MoveCommandMetrics metrics) {
        this.metrics = metrics;
    }

    @GetMapping("/perf/move-cmd")
    public String moveCmdMetrics() {
        return metrics.snapshot();
    }
}

