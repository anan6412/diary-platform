package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.TagRepository;
import com.daytrace.infrastructure.persistence.mapper.TagMapper;
import com.daytrace.infrastructure.persistence.po.TagPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 标签仓储（只读实现）。
 *
 * <p>没有分页：标签是有限枚举性质的分类维度，全站通常几十个，
 * 加一个分页只会让前端的选择器多写一个"加载更多"的逻辑。
 */
@Repository
@RequiredArgsConstructor
public class TagRepositoryImpl implements TagRepository {

    private final TagMapper tagMapper;

    @Override
    public List<Tag> findAll() {
        return tagMapper.selectList(Wrappers.<TagPO>lambdaQuery()
                        .orderByAsc(TagPO::getId))
                .stream().map(TagRepositoryImpl::toDomain).toList();
    }

    @Override
    public List<Tag> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return tagMapper.selectBatchIds(ids).stream()
                .map(TagRepositoryImpl::toDomain)
                .toList();
    }

    private static Tag toDomain(TagPO po) {
        return new Tag(po.getId(), po.getName(), po.getColor());
    }
}
