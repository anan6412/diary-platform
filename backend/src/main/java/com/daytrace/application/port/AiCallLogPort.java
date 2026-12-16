package com.daytrace.application.port;

import com.daytrace.domain.model.AiScene;

/**
 * AI 调用审计端口。
 *
 * <p>无论调用成功还是失败，都要在 {@code ai_call_log} 留一笔：成功时记 token 与耗时，
 * 失败时记错误原因。这既是成本追溯（谁在刷接口），也是任务书"操作可审计"的一部分。
 *
 * <p>写入走异步，不能让一次数据库插入的抖动影响 AI 结果返回。
 */
public interface AiCallLogPort {

    /**
     * @param userId      调用人
     * @param diaryId     关联日记，可能为空（如全局情绪报告）
     * @param scene       场景
     * @param completion  成功时的调用结果；失败传 null
     * @param success     是否成功
     * @param errorMessage 失败原因；成功传 null
     */
    void record(Long userId, Long diaryId, AiScene scene,
                AiCompletion completion, boolean success, String errorMessage);
}
