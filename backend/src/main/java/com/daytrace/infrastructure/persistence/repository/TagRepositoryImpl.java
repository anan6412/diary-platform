package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.TagRepository;
import com.daytrace.infrastructure.persistence.mapper.TagMapper;
import com.daytrace.infrastructure.persistence.po.TagPO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 标签仓储实现。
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

    @Override
    public Optional<Tag> findById(Long id) {
        return Optional.ofNullable(tagMapper.selectById(id)).map(TagRepositoryImpl::toDomain);
    }

    @Override
    public boolean existsByName(String name) {
        return tagMapper.countByNameIncludingDeleted(name) > 0;
    }

    @Override
    public boolean existsByNameExcept(String name, Long excludeId) {
        return tagMapper.countByNameIncludingDeletedExcept(name, excludeId) > 0;
    }

    @Override
    public Tag save(Tag tag) {
        if (tag.id() == null) {
            return insert(tag);
        }
        // 显式 set 而不是 updateById：updateById 会跳过 null 字段，
        // 导致"清空颜色"（color 置 null）永远写不进数据库。
        tagMapper.update(null, Wrappers.<TagPO>lambdaUpdate()
                .eq(TagPO::getId, tag.id())
                .set(TagPO::getName, tag.name())
                .set(TagPO::getColor, tag.color()));
        return tag;
    }

    @Override
    public void deleteById(Long id) {
        tagMapper.deleteById(id);
    }

    private Tag insert(Tag tag) {
        TagPO po = toPO(tag);
        try {
            tagMapper.insert(po);
        } catch (DuplicateKeyException e) {
            // 应用层已先查一次重名，这里兜住并发窗口：唯一索引才是最终裁决者。
            throw new BusinessException(ErrorCode.TAG_NAME_EXISTS, "标签名已被占用（可能已被删除过）");
        }
        return new Tag(po.getId(), tag.name(), tag.color(), tag.createdBy());
    }

    private static TagPO toPO(Tag tag) {
        TagPO po = new TagPO();
        po.setName(tag.name());
        po.setColor(tag.color());
        po.setCreatedBy(tag.createdBy());
        return po;
    }

    private static Tag toDomain(TagPO po) {
        return new Tag(po.getId(), po.getName(), po.getColor(), po.getCreatedBy());
    }
}
