package config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

/**
 * 定时任务
 * 启用 @Scheduled 注解支持，并使用自定义线程池替代默认的单线程调度器，
 * 至于具体线程使用哪个线程池,取决于@Async的配置
 * 避免多个定时任务之间互相阻塞。
 */
@Slf4j
@Configuration
@EnableScheduling
public class ScheduleConfig implements SchedulingConfigurer {

    /**
     * 定时任务调度线程池大小
     */
    private static final int SCHEDULER_POOL_SIZE = 12;

    /**
     * 线程名前缀
     */
    private static final String THREAD_NAME_PREFIX = "ovis-scheduler-";

    @Bean("taskScheduler")
    public TaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(SCHEDULER_POOL_SIZE);
        scheduler.setThreadNamePrefix(THREAD_NAME_PREFIX);
        // 线程池关闭时等待任务完成
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);
        scheduler.initialize();

        log.info("定时任务调度器初始化完成 => poolSize={}, threadNamePrefix={}",
                SCHEDULER_POOL_SIZE, THREAD_NAME_PREFIX);
        return scheduler;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar taskRegistrar) {
        taskRegistrar.setTaskScheduler(taskScheduler());
    }
}
