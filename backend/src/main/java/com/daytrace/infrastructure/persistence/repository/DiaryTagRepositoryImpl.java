package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.DiaryTagRepository;
import com.daytrace.infrastructure.persistence.mapper.DiaryTagMapper;
import com.daytrace.infrastructure.persistence.mapper.TagMapper;
import com.daytrace.infrastructure.persistence.po.DiaryTagPO;
import com.daytrace.infrastructure.persistence.po.TagPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 日记-标签关联的仓储实现。
 *
 * <p>列表页的标签查询是 N+1 的高发区：一页 10 篇日记，如果逐篇查标签就是 11 次往返。
 * {@link #findTagsByDiaryIds} 用两条 SQL（关联表 + 标签表）解决整页。
 */
@Repository
@RequiredArgsConstructor
public class DiaryTagRepositoryImpl implements DiaryTagRepository {

    private final DiaryTagMapper diaryTagMapper;
    private final TagMapper tagMapper;

    @Override
    public List<Long> findTagIdsByDiaryId(Long diaryId) {
        return diaryTagMapper.selectList(Wrappers.<DiaryTagPO>lambdaQuery()
                        .eq(DiaryTagPO::getDiaryId, diaryId)
                        .orderByAsc(DiaryTagPO::getTagId))
                .stream().map(DiaryTagPO::getTagId).toList();
    }

    @Override
    public List<Tag> findTagsByDiaryId(Long diaryId) {
        List<Long> tagIds = findTagIdsByDiaryId(diaryId);
        if (tagIds.isEmpty()) {
            return List.of();
        }
        return toTags(tagIds);
    }

    @Override
    public Map<Long, List<Tag>> findTagsByDiaryIds(Collection<Long> diaryIds) {
        if (diaryIds == null || diaryIds.isEmpty()) {
            return Map.of();
        }
        List<DiaryTagPO> links = diaryTagMapper.selectList(Wrappers.<DiaryTagPO>lambdaQuery()
                .in(DiaryTagPO::getDiaryId, diaryIds));
        if (links.isEmpty()) {
            return Map.of();
        }

        List<Long> tagIds = links.stream().map(DiaryTagPO::getTagId).distinct().toList();
        Map<Long, Tag> tagById = toTags(tagIds).stream()
                .collect(Collectors.toMap(Tag::id, Function.identity()));

        Map<Long, List<Tag>> result = new HashMap<>();
        for (DiaryTagPO link : links) {
            Tag tag = tagById.get(link.getTagId());
            if (tag != null) {
                result.computeIfAbsent(link.getDiaryId(), key -> new java.util.ArrayList<>()).add(tag);
            }
        }
        return result;
    }

    /**
     * 覆盖式重设。
     *
     * <p>先删后插，中间没有"比较差异"的优化。原因是标签最多 5 个，
     * 算差异带来的复杂度远大于它省下的那几次写入；而且覆盖式写入天然幂等。
     */
    @Override
    public void replaceTags(Long diaryId, List<Long> tagIds) {
        diaryTagMapper.delete(Wrappers.<DiaryTagPO>lambdaQuery()
                .eq(DiaryTagPO::getDiaryId, diaryId));
        if (tagIds == null || tagIds.isEmpty()) {
            return;
        }
        tagIds.stream().distinct()
                .map(tagId -> DiaryTagPO.of(diaryId, tagId))
                .forEach(diaryTagMapper::insert);
    }

    @Override
    public int removeByTagId(Long tagId) {
        return diaryTagMapper.delete(Wrappers.<DiaryTagPO>lambdaQuery()
                .eq(DiaryTagPO::getTagId, tagId));
    }

    private List<Tag> toTags(List<Long> tagIds) {
        return tagMapper.selectBatchIds(tagIds).stream()
                .map(DiaryTagRepositoryImpl::toDomain)
                .toList();
    }

    private static Tag toDomain(TagPO po) {
        return new Tag(po.getId(), po.getName(), po.getColor(), po.getCreatedBy());
    }
}
