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

    /**
     * 清理某个标签的全部日记关联。
     *
     * <p>删除标签时必须调用：{@code tag} 走的是软删除（UPDATE deleted = 1），
     * 外键 {@code fk_dt_tag ... ON DELETE CASCADE} 不会触发，关联行会变成
     * 指向"已删除标签"的孤儿数据。标签可以被重新分配但名字不能再建，
     * 所以这些孤儿行永远不会被复用，只会污染后续的按标签统计。
     *
     * @return 被清理的关联行数，便于日志与测试断言
     */
    int removeByTagId(Long tagId);
}
