package com.ovis.cloud.equipment.web.controller;

import com.ovis.cloud.equipment.service.MoveCommandMetrics;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * core-equipment 运控链路性能查询端点。
 * <p>
 * GET /perf/move-cmd → CE侧统计（CE内部处理耗时）
 * <p>
 * 全链路四段耗时由 message-engine 的同名接口提供，两者配合使用：
 * <pre>
 *   [CE侧]
 *   GET http://ce-host:8082/perf/move-cmd
 *   → samples=N | CE内部处理 avg=Xms min=X max=X p95=X p99=X
 *
 *   [DE侧 - 全链路]
 *   GET http://de-host:8083/perf/move-cmd
 *   → samples=N | E2E ... | HT/CE处理 ... | Redis Stream中转 ... | DE处理 ...
 * </pre>
 */
@RestController
@RequestMapping("/perf")
public class PerfController {

    private final MoveCommandMetrics metrics;

    public PerfController(MoveCommandMetrics metrics) {
        this.metrics = metrics;
    }

    /**
     * 查询 CE 侧运控指令性能快照。
     * <p>
     * 返回格式示例：
     * <pre>
     * samples=150 | CE内部处理 avg=2.3 min=1 max=12 p95=8 p99=11
     * </pre>
     */
    @GetMapping("/move-cmd")
    public String moveCmdMetrics() {
        return metrics.snapshot();
    }
}

