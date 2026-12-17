package com.daytrace.application.dto;

/**
 * 一次互动操作的结果。
 *
 * <p>{@code active} 表达"这次操作之后是开启还是取消"：点赞接口是 toggle 语义，
 * 前端拿到 {@code active=false} 就知道该把红心变回空心，不必自己记状态再取反。
 *
 * @param diaryId  互动目标日记
 * @param type     互动类型 LIKE / FAVORITE
 * @param active   true 已点赞/收藏，false 已取消
 * @param stats    操作后的最新统计，前端直接覆盖显示，省一次回查
 */
public record ReactionResultVO(
        Long diaryId,
        String type,
        boolean active,
        ReactionStatsVO stats
) {
}
