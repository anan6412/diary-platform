package com.daytrace.infrastructure.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步执行配置。
 *
 * <p>目前只有操作审计日志用到异步：它是一次"旁路写入"，让 HTTP 线程等着 MySQL 插一行
 * 完全没有必要。
 *
 * <h2>线程池参数的取舍</h2>
 * <ul>
 *   <li><b>core 1 / max 2</b>：审计写入是纯 IO 且量不大，多线程只会加剧数据库争用，
 *       而不是提高吞吐；</li>
 *   <li><b>队列 500 + DiscardPolicy</b>：队列满说明数据库已经严重跟不上，
 *       此时<b>丢日志</b>比阻塞用户请求正确。用 CallerRunsPolicy 会把压力反弹回
 *       HTTP 线程，等于没异步；用 AbortPolicy 会在拒绝策略里抛异常；</li>
 *   <li><b>优雅停机等待 5 秒</b>：进程重启时给队列里的日志一个落盘窗口。</li>
 * </ul>
 *
 * <h2>为什么不直接用默认线程池</h2>
 * 显式命名 {@code auditExecutor}，并在 {@code @Async} 里指名使用：
 * 将来若加了别的异步任务（如 WebSocket 广播），不会和审计抢同一批线程，
 * 也不会因为审计队列积压把推送卡住。
 */
@Configuration
@EnableAsync
@Slf4j
public class AsyncConfig {

    public static final String AUDIT_EXECUTOR = "auditExecutor";

    @Bean(AUDIT_EXECUTOR)
    public ThreadPoolTaskExecutor auditExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("audit-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        executor.initialize();
        return executor;
    }
}
