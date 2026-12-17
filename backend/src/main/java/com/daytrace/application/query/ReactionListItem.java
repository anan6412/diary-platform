package com.daytrace.application.query;

import java.time.LocalDateTime;

/**
 * 互动列表行（读模型）。
 *
 * <p>在 reaction 表基础上补了日记标题和作者，供"我的点赞/收藏"页直接渲染。
 *
 * @param type       LIKE / FAVORITE
 * @param typeLabel  中文类型，前端不再维护映射
 */
public record ReactionListItem(
        Long id,
        Long diaryId,
        String diaryTitle,
        Long diaryAuthorId,
        String type,
        String typeLabel,
        LocalDateTime createdAt
) {
}
