package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.application.dto.ReactionStatsVO;
import com.daytrace.application.port.ReactionQueryPort;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReactionListItem;
import com.daytrace.domain.model.ReactionType;
import com.daytrace.infrastructure.persistence.mapper.DiaryMapper;
import com.daytrace.infrastructure.persistence.mapper.ReactionMapper;
import com.daytrace.infrastructure.persistence.po.DiaryPO;
import com.daytrace.infrastructure.persistence.po.ReactionPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 互动读模型适配器。
 *
 * <p>三件事：
 * <ol>
 *   <li>统计某篇日记的点赞/收藏数，并顺带算出当前用户是否已互动；</li>
 *   <li>判断某条互动是否已存在（toggle 用）；</li>
 *   <li>"我的点赞/收藏"分页列表，批量补日记标题，避免 N+1 查询。</li>
 * </ol>
 *
 * <p>数量用 {@code selectCount} 而不是把整表捞出来数：{@code idx_reaction_diary_type}
 * 覆盖索引让计数不回表。
 */
@Repository
@RequiredArgsConstructor
public class ReactionQueryAdapter implements ReactionQueryPort {

    private final ReactionMapper reactionMapper;
    private final DiaryMapper diaryMapper;

    @Override
    public ReactionStatsVO statsOfDiary(Long diaryId, Long viewerId) {
        if (diaryId == null) {
            return new ReactionStatsVO(0, 0, false, false);
        }
        long likeCount = count(diaryId, ReactionType.LIKE.name());
        long favoriteCount = count(diaryId, ReactionType.FAVORITE.name());

        boolean liked = viewerId != null && countExists(diaryId, viewerId, ReactionType.LIKE.name());
        boolean favorited = viewerId != null && countExists(diaryId, viewerId, ReactionType.FAVORITE.name());
        return new ReactionStatsVO(likeCount, favoriteCount, liked, favorited);
    }

    @Override
    public boolean exists(Long diaryId, Long userId, String type) {
        if (diaryId == null || userId == null || type == null) {
            return false;
        }
        return countExists(diaryId, userId, type);
    }

    @Override
    public PageResult<ReactionListItem> listByUser(Long userId, String type, int page, int size) {
        if (userId == null) {
            return PageResult.empty(page, size);
        }
        QueryWrapper<ReactionPO> wrapper = Wrappers.query();
        wrapper.eq("user_id", userId);
        if (type != null) {
            wrapper.eq("type", type);
        }
        wrapper.orderByDesc("created_at").orderByDesc("id");

        Page<ReactionPO> result =
                reactionMapper.selectPage(new Page<>(page, size), wrapper);
        return PageResult.of(enrich(result.getRecords()), result.getTotal(),
                result.getCurrent(), result.getSize());
    }

    private long count(Long diaryId, String type) {
        return reactionMapper.selectCount(Wrappers.<ReactionPO>lambdaQuery()
                .eq(ReactionPO::getDiaryId, diaryId)
                .eq(ReactionPO::getType, type));
    }

    private boolean countExists(Long diaryId, Long userId, String type) {
        return reactionMapper.selectCount(Wrappers.<ReactionPO>lambdaQuery()
                .eq(ReactionPO::getDiaryId, diaryId)
                .eq(ReactionPO::getUserId, userId)
                .eq(ReactionPO::getType, type)) > 0;
    }

    /** 批量补日记标题与作者：一次 IN 查询，避免列表每条都查一次日记表。 */
    private List<ReactionListItem> enrich(List<ReactionPO> reactions) {
        if (reactions.isEmpty()) {
            return List.of();
        }
        List<Long> diaryIds = reactions.stream().map(ReactionPO::getDiaryId).distinct().toList();
        Map<Long, DiaryPO> diaries = diaryIds.isEmpty() ? Map.of()
                : diaryMapper.selectBatchIds(diaryIds).stream()
                        .collect(Collectors.toMap(DiaryPO::getId, Function.identity(), (a, b) -> a));

        return reactions.stream()
                .map(po -> {
                    DiaryPO diary = diaries.get(po.getDiaryId());
                    ReactionType type = ReactionType.of(po.getType());
                    return new ReactionListItem(
                            po.getId(),
                            po.getDiaryId(),
                            diary == null ? null : diary.getTitle(),
                            diary == null ? null : diary.getAuthorId(),
                            type.name(),
                            type.getLabel(),
                            po.getCreatedAt());
                })
                .toList();
    }
}
