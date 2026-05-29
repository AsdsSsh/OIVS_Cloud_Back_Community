package config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 公共线程池
 * 各微服务引入 common 模块后即可通过 @Async("commonExecutor") 使用该线程池，
 * 也可以直接注入 Executor bean。
 */
@Slf4j
@Configuration
@EnableAsync
public class ThreadPoolConfig {

    /**
     * 核心线程数（默认 CPU 核心数）
     */
    private static final int CORE_POOL_SIZE = Runtime.getRuntime().availableProcessors();

    /**
     * 最大线程数
     */
    private static final int MAX_POOL_SIZE = CORE_POOL_SIZE * 2;

    /**
     * 队列容量
     */
    private static final int QUEUE_CAPACITY = 500;

    /**
     * 线程空闲存活时间（秒）
     */
    private static final int KEEP_ALIVE_SECONDS = 60;

    /**
     * 线程名前缀
     */
    private static final String THREAD_NAME_PREFIX = "ovis-common-";

    /**
     * 设备推送线程池核心线程数
     */
    private static final int DEVICE_PUSH_CORE_POOL_SIZE = Math.max(4, CORE_POOL_SIZE * 2);

    /**
     * 设备推送线程池最大线程数
     */
    private static final int DEVICE_PUSH_MAX_POOL_SIZE = Math.max(8, CORE_POOL_SIZE * 4);

    /**
     * 设备推送线程池队列容量
     */
    private static final int DEVICE_PUSH_QUEUE_CAPACITY = 200;

    /**
     * 设备推送线程名前缀
     */
    private static final String DEVICE_PUSH_THREAD_NAME_PREFIX = "ovis-device-push-";

    @Bean("commonExecutor")
    public Executor commonExecutor() {
        ThreadPoolTaskExecutor executor = buildExecutor(
                CORE_POOL_SIZE,
                MAX_POOL_SIZE,
                QUEUE_CAPACITY,
                THREAD_NAME_PREFIX
        );

        log.info("公共线程池初始化完成 => corePoolSize={}, maxPoolSize={}, queueCapacity={}",
                CORE_POOL_SIZE, MAX_POOL_SIZE, QUEUE_CAPACITY);
        return executor;
    }

    /**
     * 设备推送专用线程池
     * 避免高频设备查询/推送挤占公共异步线程池。
     */
    @Bean("devicePushExecutor")
    public Executor devicePushExecutor() {
        ThreadPoolTaskExecutor executor = buildExecutor(
                DEVICE_PUSH_CORE_POOL_SIZE,
                DEVICE_PUSH_MAX_POOL_SIZE,
                DEVICE_PUSH_QUEUE_CAPACITY,
                DEVICE_PUSH_THREAD_NAME_PREFIX
        );

        log.info("设备推送线程池初始化完成 => corePoolSize={}, maxPoolSize={}, queueCapacity={}",
                DEVICE_PUSH_CORE_POOL_SIZE, DEVICE_PUSH_MAX_POOL_SIZE, DEVICE_PUSH_QUEUE_CAPACITY);
        return executor;
    }

    private ThreadPoolTaskExecutor buildExecutor(int corePoolSize,
                                                 int maxPoolSize,
                                                 int queueCapacity,
                                                 String threadNamePrefix) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(KEEP_ALIVE_SECONDS);
        executor.setThreadNamePrefix(threadNamePrefix);
        // 拒绝策略：由调用线程执行
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 等待所有任务结束后再关闭线程池
        executor.setWaitForTasksToCompleteOnShutdown(true);
        // 等待终止的最大秒数
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
