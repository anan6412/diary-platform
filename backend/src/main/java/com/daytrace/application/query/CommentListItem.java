package com.daytrace.application.query;

import java.time.LocalDateTime;

/**
 * 评论列表行（读模型）。
 *
 * <p>比数据库多一个 {@code authorName}：评论区要显示"张三 说：..."，
 * 而不是甩一个用户 ID 给前端。作者昵称是一次批量补数查出来的，见 {@code CommentQueryAdapter}。
 *
 * <p>{@code canDelete} 由应用层结合当前登录人算出，前端据此决定要不要显示"删除"按钮，
 * 不必在前端复刻一遍"我写的 / 我日记下的"这套归属规则。
 *
 * @param authorName 评论人昵称，取昵称优先、退回登录名
 * @param canDelete  当前查看者是否有权删除这条评论
 */
public record CommentListItem(
        Long id,
        Long diaryId,
        Long authorId,
        String authorName,
        String content,
        String status,
        String statusLabel,
        LocalDateTime createdAt,
        boolean canDelete
) {
}
