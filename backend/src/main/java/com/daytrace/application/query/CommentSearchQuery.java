package com.daytrace.application.query;

import com.daytrace.domain.model.CommentStatus;

/**
 * 评论列表查询条件。
 *
 * <p>规范化放在构造函数里：任何入口进来都得到同一套合法参数。
 * 上限 100 与 MyBatis-Plus 分页插件保持一致。
 *
 * @param diaryId  限定日记；{@code null} 表示不限（仅管理端使用）
 * @param status   状态过滤；{@code null} 表示不限
 * @param viewerId 当前查看者，用于算 {@code canDelete}
 */
public record CommentSearchQuery(
        int page,
        int size,
        Long diaryId,
        String status,
        Long viewerId
) {

    private static final int MAX_PAGE_SIZE = 100;

    public CommentSearchQuery {
        page = Math.max(page, 1);
        size = size <= 0 ? 10 : Math.min(size, MAX_PAGE_SIZE);
        status = normalizeStatus(status);
    }

    /** 前台某篇日记的评论：只看可见的，前端改参数也翻不出被隐藏的内容。 */
    public static CommentSearchQuery visibleOfDiary(Long diaryId, Long viewerId, int page, int size) {
        return new CommentSearchQuery(page, size, diaryId, CommentStatus.VISIBLE.name(), viewerId);
    }

    /** 管理端列表：不传状态时不限，能看到被隐藏的评论。 */
    public static CommentSearchQuery manage(int page, int size, Long diaryId, String status, Long viewerId) {
        return new CommentSearchQuery(page, size, diaryId, status, viewerId);
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        return CommentStatus.of(status).name();
    }
}
