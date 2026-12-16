package com.daytrace.infrastructure.persistence.repository;

import com.daytrace.application.port.AiCallLogPort;
import com.daytrace.application.port.AiCompletion;
import com.daytrace.domain.model.AiScene;
import com.daytrace.infrastructure.config.AsyncConfig;
import com.daytrace.infrastructure.persistence.mapper.AiCallLogMapper;
import com.daytrace.infrastructure.persistence.po.AiCallLogPO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * AI 调用审计的异步落库实现。
 *
 * <p>与 {@code OperationLogAppenderImpl} 同一套路：业务线程只管组装数据，
 * 真正 insert 丢进审计线程池，且吞掉异常 —— 绝不能因为日志表抖动让 AI 功能报错。
 *
 * <p>createdAt 显式写入当前时间，不依赖数据库默认值（队列积压时不至于记成落库时刻）。
 */
@Repository
@RequiredArgsConstructor
@Slf4j
public class AiCallLogWriterImpl implements AiCallLogPort {

    private final AiCallLogMapper aiCallLogMapper;

    @Async(AsyncConfig.AUDIT_EXECUTOR)
    @Override
    public void record(Long userId, Long diaryId, AiScene scene,
                       AiCompletion completion, boolean success, String errorMessage) {
        try {
            AiCallLogPO po = AiCallLogPO.builder()
                    .userId(userId)
                    .diaryId(diaryId)
                    .scene(scene.name())
                    .success(success ? 1 : 0)
                    .errorMessage(errorMessage)
                    .createdAt(LocalDateTime.now())
                    .build();
            if (completion != null) {
                po.setProvider(completion.provider());
                po.setModel(completion.model());
                po.setPromptTokens(completion.promptTokens());
                po.setOutputTokens(completion.outputTokens());
                po.setCostMs((int) Math.min(completion.costMs(), Integer.MAX_VALUE));
            }
            aiCallLogMapper.insert(po);
        } catch (Exception e) {
            log.warn("AI 调用审计落库失败（scene={}, userId={}）：{}", scene, userId, e.toString());
        }
    }
}
