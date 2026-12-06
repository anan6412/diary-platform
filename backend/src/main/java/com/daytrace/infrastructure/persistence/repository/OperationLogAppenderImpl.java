package com.daytrace.infrastructure.persistence.repository;

import com.daytrace.application.port.OperationLogAppender;
import com.daytrace.application.query.OperationLogEntry;
import com.daytrace.infrastructure.config.AsyncConfig;
import com.daytrace.infrastructure.persistence.mapper.OperationLogMapper;
import com.daytrace.infrastructure.persistence.po.OperationLogPO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Repository;

/**
 * 审计日志异步写入实现。
 *
 * <p><b>异步的边界就在这一个方法上。</b>调用方（切面）在请求线程里完成身份、IP、
 * 参数摘要的组装，这里只负责落一行数据 —— 因为 {@code RequestContextHolder} 和
 * {@code SecurityContextHolder} 都绑定线程，到了线程池里就取不到了，
 * 必须"在正确的线程里取数据，在合适的线程里做 IO"。
 *
 * <p>方法内部再套一层 try/catch：{@code @Async} 的异常不会传回调用方，
 * 而是交给 {@code AsyncUncaughtExceptionHandler}，默认实现只打一条 error 日志，
 * 这里主动吞掉并降级为 warn，避免数据库抖动时刷屏。
 *
 * <p>注意 {@code @Async} 只对<b>跨 Bean 调用</b>生效：{@code OperationLogAspect} 注入的是
 * {@link OperationLogAppender} 接口，实际拿到的是代理对象，所以能进线程池；
 * 如果哪天有人在同个类里自调用 {@code append}，会退化成同步执行——这是 Spring AOP 的
 * 老陷阱，改这里时留意。
 */
@Repository
@RequiredArgsConstructor
@Slf4j
public class OperationLogAppenderImpl implements OperationLogAppender {

    private final OperationLogMapper operationLogMapper;

    @Async(AsyncConfig.AUDIT_EXECUTOR)
    @Override
    public void append(OperationLogEntry entry) {
        if (entry == null) {
            return;
        }
        try {
            operationLogMapper.insert(toPO(entry));
        } catch (Exception e) {
            // 日志写不进去只能放弃：不允许因为审计失败回溯影响业务
            log.warn("操作审计落库失败（module={}, action={}）：{}",
                    entry.module(), entry.action(), e.toString());
        }
    }

    private static OperationLogPO toPO(OperationLogEntry entry) {
        OperationLogPO po = new OperationLogPO();
        po.setUserId(entry.userId());
        po.setUsername(entry.username());
        po.setModule(entry.module());
        po.setAction(entry.action());
        po.setMethod(entry.method());
        po.setUri(entry.uri());
        po.setIp(entry.ip());
        po.setSuccess(entry.success() ? 1 : 0);
        po.setCostMs(entry.costMs());
        po.setDetail(entry.detail());
        // 显式写入请求发生时间：依赖 DB 的 DEFAULT CURRENT_TIMESTAMP 会记成"落库那一刻"，
        // 在队列积压时能差出好几秒，排查时序问题会误判
        po.setCreatedAt(entry.createdAt());
        return po;
    }
}
