package com.daytrace.application.dto;

import com.daytrace.application.query.ReportListItem;

import java.time.LocalDateTime;

/**
 * 举报单视图对象。
 *
 * <p>同时承担两个视角：举报人看自己的单子（关心"处理到哪了、为什么不成立"），
 * 审核员看队列（关心"被举报的是哪篇、谁举报的"）。字段取两者并集，
 * 没必要为了"少暴露一个昵称"拆成两套 —— 昵称本来就是公开信息。
 *
 * @param diaryTitle 为 {@code null} 表示被举报日记已被作者删除
 * @param statusLabel 中文状态，前端不必再维护一份映射表
 */
public record ReportVO(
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

    public static ReportVO of(ReportListItem item) {
        return new ReportVO(
                item.id(),
                item.diaryId(),
                item.diaryTitle(),
                item.diaryStatus(),
                item.diaryAuthorId(),
                item.reporterId(),
                item.reporterName(),
                item.reason(),
                item.status(),
                item.statusLabel(),
                item.handledBy(),
                item.handlerName(),
                item.handleRemark(),
                item.handledAt(),
                item.createdAt(),
                item.pendingReportsOfDiary());
    }
}
