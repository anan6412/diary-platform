package com.daytrace.domain.repository;

import com.daytrace.domain.model.Tag;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 日记-标签关联仓储。
 *
 * <p>关联关系不放进 {@code Diary} 聚合内部：一篇文章最多挂几个标签，但标签库是全量的，
 * 把标签集合塞进聚合会让"改一个标签名"和"改一篇日记"争抢同一个聚合根。
 */
public interface DiaryTagRepository {

    List<Long> findTagIdsByDiaryId(Long diaryId);

    List<Tag> findTagsByDiaryId(Long diaryId);

    /**
     * 批量取多篇日记的标签，供列表页使用。
     *
     * <p>返回 {@code diaryId -> tags}，一次查询解决，避免"一页 20 篇日记发 20 次查询"。
     */
    Map<Long, List<Tag>> findTagsByDiaryIds(Collection<Long> diaryIds);

    /**
     * 覆盖式重设标签。
     *
     * <p>语义是"最终状态"：传 {@code [1,3]} 表示这篇只保留标签 1 和 3。
     */
    void replaceTags(Long diaryId, List<Long> tagIds);
}
