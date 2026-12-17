package com.daytrace.application.port;

import com.daytrace.application.dto.ReactionStatsVO;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReactionListItem;

/**
 * 互动读模型端口。
 *
 * <p>写侧只管"增删一条互动"，读侧负责计数、是否已互动、补日记标题这类拼装查询。
 * 计数与"我赞过吗"合并成一个 {@link ReactionStatsVO}，前端一次请求拿到全部展示信息。
 */
public interface ReactionQueryPort {

    /** 某篇日记的点赞数/收藏数 + 指定用户是否已互动。viewerId 为 null 时只统计数量。 */
    ReactionStatsVO statsOfDiary(Long diaryId, Long viewerId);

    /** 某人对某篇日记某类互动是否存在（soft-deleted 的不算）。 */
    boolean exists(Long diaryId, Long userId, String type);

    /** "我的点赞/收藏"分页列表，可按类型筛选。 */
    PageResult<ReactionListItem> listByUser(Long userId, String type, int page, int size);
}
