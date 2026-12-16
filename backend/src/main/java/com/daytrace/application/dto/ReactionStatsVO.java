package com.daytrace.application.dto;

/**
 * 某篇日记的互动统计（详情/列表页展示用）。
 *
 * <p>把"数量"和"当前用户是否已互动"合并成一次返回，前端一次请求就能同时渲染
 * 点赞数、收藏数和按钮高亮状态，不必先拿数量再逐个问"我赞过吗"。
 *
 * @param likeCount    点赞数
 * @param favoriteCount 收藏数
 * @param liked        当前登录用户是否已点赞
 * @param favorited    当前登录用户是否已收藏
 */
public record ReactionStatsVO(
        long likeCount,
        long favoriteCount,
        boolean liked,
        boolean favorited
) {
}
