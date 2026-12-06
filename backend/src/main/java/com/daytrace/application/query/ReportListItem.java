package com.daytrace.application.query;

import java.time.LocalDateTime;

/**
 * 举报列表行（读模型）。
 *
 * <p>比数据库多了三个"要看别的表"的字段：{@code diaryTitle}、{@code reporterName}、
 * {@code handlerName}。审核员在队列里看到的必须是一句人话（"《冬日窗边》被 张三 举报"），
 * 而不是三个 ID 让他自己拼。
 *
 * <p>{@code diaryTitle} 为 {@code null} 表示日记已被作者删除 —— 此时举报仍然保留，
 * 因为"内容删了但举报记录也该消失"会让恶意举报无成本（删了重发就洗白了）。
 *
 * @param pendingReportsOfDiary 同一篇日记还有多少条待处理举报，用于提示"多人举报"
 */
public record ReportListItem(
        Long id,
        Long diaryId,
        String diaryTitle,
        String diaryStatus,
        Long diaryAuthorId,
        Long reporterId,
        String reporterName,
        String reason,
        String status,
        String statusLabel,
        Long handledBy,
        String handlerName,
        String handleRemark,
        LocalDateTime handledAt,
        LocalDateTime createdAt,
        long pendingReportsOfDiary
) {
}
