package com.daytrace.domain.repository;

import com.daytrace.domain.model.Tag;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 标签仓储。
 *
 * <p>读：列出可选标签、按 ID 批量校验（写日记时用）。
 * 写：新建、改名、删除，只由运营模块调用。
 *
 * <p><b>重名判断有两个方法，不能合并：</b>{@link #existsByName} 查的是"含已删除"的全集，
 * 因为 {@code uk_tag_name} 是唯一索引且不含 {@code deleted} 列，
 * 软删除的标签仍然占着这个名字。若只查未删除的，用户"删掉『日常』再建『日常』"
 * 就会穿过应用层校验，最后撞唯一索引变成 500。
 */
public interface TagRepository {

    /** 全部可用标签，按 ID 升序，供写日记时的标签选择器使用。 */
    List<Tag> findAll();

    /** 按 ID 批量取，用于校验与回填。 */
    List<Tag> findByIds(Collection<Long> ids);

    Optional<Tag> findById(Long id);

    /** 名字是否被占用，<b>包含已软删除的标签</b>。 */
    boolean existsByName(String name);

    /** 改名时的占用判断：排除自己，同样包含已软删除的标签。 */
    boolean existsByNameExcept(String name, Long excludeId);

    /** 新建或更新：{@code id} 为空时插入。 */
    Tag save(Tag tag);

    /** 软删除。调用方负责先清理 {@code diary_tag} 关联。 */
    void deleteById(Long id);
}
