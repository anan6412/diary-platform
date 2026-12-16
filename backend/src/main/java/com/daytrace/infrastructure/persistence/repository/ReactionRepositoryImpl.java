package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Reaction;
import com.daytrace.domain.model.ReactionType;
import com.daytrace.domain.repository.ReactionRepository;
import com.daytrace.infrastructure.persistence.mapper.ReactionMapper;
import com.daytrace.infrastructure.persistence.po.ReactionPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 互动仓储的 MyBatis-Plus 实现。
 *
 * <p>只做领域对象与 PO 的类型互转，不放业务判断 —— 与 {@code AnnouncementRepositoryImpl}
 * 同一原则。删除是物理删除（见 {@link ReactionPO} 说明）。
 */
@Repository
@RequiredArgsConstructor
public class ReactionRepositoryImpl implements ReactionRepository {

    private final ReactionMapper reactionMapper;

    @Override
    public Optional<Reaction> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(reactionMapper.selectById(id)).map(ReactionRepositoryImpl::toDomain);
    }

    @Override
    public Optional<Reaction> findByDiaryAndUserAndType(Long diaryId, Long userId, ReactionType type) {
        if (diaryId == null || userId == null || type == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(reactionMapper.selectOne(Wrappers.<ReactionPO>lambdaQuery()
                        .eq(ReactionPO::getDiaryId, diaryId)
                        .eq(ReactionPO::getUserId, userId)
                        .eq(ReactionPO::getType, type.name())))
                .map(ReactionRepositoryImpl::toDomain);
    }

    @Override
    public Reaction save(Reaction reaction) {
        ReactionPO po = new ReactionPO();
        po.setDiaryId(reaction.getDiaryId());
        po.setUserId(reaction.getUserId());
        po.setType(reaction.getType().name());
        reactionMapper.insert(po);
        return toDomain(po);
    }

    @Override
    public void deleteById(Long id) {
        if (id != null) {
            reactionMapper.deleteById(id);
        }
    }

    @Override
    public void deleteByDiaryAndUser(Long diaryId, Long userId) {
        reactionMapper.delete(Wrappers.<ReactionPO>lambdaQuery()
                .eq(ReactionPO::getDiaryId, diaryId)
                .eq(ReactionPO::getUserId, userId));
    }

    private static Reaction toDomain(ReactionPO po) {
        return Reaction.restore(po.getId(), po.getDiaryId(), po.getUserId(),
                ReactionType.of(po.getType()), po.getCreatedAt());
    }
}
