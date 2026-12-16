package com.daytrace.application.service;

import com.daytrace.application.dto.ReactionResultVO;
import com.daytrace.application.dto.ReactionStatsVO;
import com.daytrace.application.dto.ReactionVO;
import com.daytrace.application.port.ReactionQueryPort;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReactionListItem;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Reaction;
import com.daytrace.domain.model.ReactionType;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.domain.repository.ReactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 点赞 / 收藏用例。
 *
 * <p>核心是 {@link #toggle} 的幂等语义：同一用户在同一篇日记上的同类互动只有一条记录，
 * 再点一次就取消。判定顺序不能换：
 * <ol>
 *   <li>日记在不在 —— 不存在直接 404，不区分"没这篇"和"你看不到这篇"；</li>
 *   <li>能不能互动 —— 只有已发布且公开的日记可点赞/收藏，私密/待审/下架都不行；</li>
 *   <li>是不是给自己互动 —— 领域层守护，避免刷数据；</li>
 *   <li>是新增还是取消 —— 查已有记录，有则删、无则建。</li>
 * </ol>
 *
 * <p>每次操作后回读统计一起返回，前端一次请求就能更新计数和按钮状态，
 * 不需要"操作完再查一遍"。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReactionApplicationService {

    private final DiaryRepository diaryRepository;
    private final ReactionRepository reactionRepository;
    private final ReactionQueryPort reactionQueryPort;

    /**
     * 点赞/收藏（toggle 语义）。
     *
     * @param operator 当前登录用户
     * @param diaryId  目标日记
     * @param typeStr  LIKE 或 FAVORITE
     * @return 操作后的状态与最新统计
     */
    @Transactional(rollbackFor = Exception.class)
    public ReactionResultVO toggle(LoginUser operator, Long diaryId, String typeStr) {
        ReactionType type = ReactionType.of(typeStr);

        Diary diary = diaryRepository.findById(diaryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));
        if (diary.getStatus() != DiaryStatus.PUBLISHED || !diary.isPublicVisible()) {
            throw new BusinessException(ErrorCode.REACTION_DIARY_NOT_AVAILABLE,
                    "只能点赞或收藏已公开且未收回的日记，当前状态为「" + diary.getStatus().getLabel() + "」");
        }

        // 给自己互动由聚合根守护；即使已有旧记录（历史数据），取消操作也不该被这里拦下
        Optional<Reaction> existing =
                reactionRepository.findByDiaryAndUserAndType(diaryId, operator.id(), type);

        boolean active;
        if (existing.isPresent()) {
            reactionRepository.deleteById(existing.get().getId());
            active = false;
            log.info("取消互动：diaryId={}, userId={}, type={}", diaryId, operator.id(), type);
        } else {
            Reaction reaction = Reaction.create(diaryId, operator.id(), type, diary.getAuthorId());
            reactionRepository.save(reaction);
            active = true;
            log.info("新增互动：diaryId={}, userId={}, type={}", diaryId, operator.id(), type);
        }

        return new ReactionResultVO(diaryId, type.name(), active,
                reactionQueryPort.statsOfDiary(diaryId, operator.id()));
    }

    /** 某篇日记的互动统计（详情/列表页渲染按钮用）。 */
    @Transactional(readOnly = true)
    public ReactionStatsVO statsOfDiary(LoginUser operator, Long diaryId) {
        return reactionQueryPort.statsOfDiary(diaryId, operator == null ? null : operator.id());
    }

    /** "我的点赞/收藏"分页列表，可按类型筛选（type 传 null 表示全部）。 */
    @Transactional(readOnly = true)
    public PageResult<ReactionVO> listMine(LoginUser operator, String typeStr, int page, int size) {
        String type = normalizeType(typeStr);
        PageResult<ReactionListItem> result =
                reactionQueryPort.listByUser(operator.id(), type, page, size);
        return PageResult.of(result.records().stream().map(ReactionVO::of).toList(),
                result.total(), result.page(), result.size());
    }

    /** type 为空表示不限类型；否则校验并规范化为大写枚举名。 */
    private static String normalizeType(String typeStr) {
        if (typeStr == null || typeStr.isBlank()) {
            return null;
        }
        return ReactionType.of(typeStr).name();
    }
}
