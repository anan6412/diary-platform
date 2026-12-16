package com.daytrace.application.dto;

import com.daytrace.application.query.ReactionListItem;

import java.time.LocalDateTime;

/**
 * 单条互动视图（"我的点赞/收藏"列表用）。
 *
 * <p>带出日记标题和作者，让用户在一页里就能认出"这是哪篇日记"，
 * 而不是对着一个 diaryId 去翻。
 *
 * @param diaryTitle    日记标题，日记已删除时为 null
 * @param diaryAuthorId 日记作者 ID，用于前端跳详情时的归属展示
 */
public record ReactionVO(
        Long id,
        Long diaryId,
        String diaryTitle,
        Long diaryAuthorId,
        String type,
        String typeLabel,
        LocalDateTime createdAt
) {

    public static ReactionVO of(ReactionListItem item) {
        return new ReactionVO(
                item.id(),
                item.diaryId(),
                item.diaryTitle(),
                item.diaryAuthorId(),
                item.type(),
                item.typeLabel(),
                item.createdAt());
    }
}
