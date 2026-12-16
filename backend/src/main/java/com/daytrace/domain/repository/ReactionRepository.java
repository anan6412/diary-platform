package com.daytrace.domain.repository;

import com.daytrace.domain.model.Reaction;
import com.daytrace.domain.model.ReactionType;

import java.util.List;
import java.util.Optional;

/**
 * 互动写侧仓储。
 *
 * <p>与 {@code AnnouncementRepository} 同一套 CQRS 切分：
 * 写侧只声明领域需要的原子操作，列表/计数这类读操作走 {@code ReactionQueryPort}。
 */
public interface ReactionRepository {

    Optional<Reaction> findById(Long id);

    /** 查某人对某篇日记的某类互动，用于 toggle 判断"是新增还是取消"。 */
    Optional<Reaction> findByDiaryAndUserAndType(Long diaryId, Long userId, ReactionType type);

    Reaction save(Reaction reaction);

    void deleteById(Long id);

    /** 删除某人对某篇日记的全部互动（日记下架/删除时的清理入口）。 */
    void deleteByDiaryAndUser(Long diaryId, Long userId);
}
