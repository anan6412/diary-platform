package com.daytrace.application.dto;

import com.daytrace.application.query.CommentListItem;

/**
 * 评论视图对象。
 *
 * <p>与 {@code ReportVO} 一致：从读模型直接映射。评论区不需要两套视角，
 * 一份结构同时服务前台读者与后台管理端，字段取并集。
 */
public record CommentVO(
        Long id,
        Long diaryId,
        Long authorId,
        String authorName,
        String content,
        String status,
        String statusLabel,
        boolean canDelete
) {

    public static CommentVO of(CommentListItem item) {
        return new CommentVO(
                item.id(),
                item.diaryId(),
                item.authorId(),
                item.authorName(),
                item.content(),
                item.status(),
                item.statusLabel(),
                item.canDelete());
    }
}
