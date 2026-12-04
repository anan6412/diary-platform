package com.daytrace.domain.repository;

import com.daytrace.domain.model.Tag;

import java.util.Collection;
import java.util.List;

/**
 * 标签仓储（只读部分）。
 *
 * <p>标签的增删改归属运营模块；日记模块只做两件事：列出可选标签、校验提交的标签 ID 是否存在。
 */
public interface TagRepository {

    /** 全部可用标签，按 ID 升序，供写日记时的标签选择器使用。 */
    List<Tag> findAll();

    /** 按 ID 批量取，用于校验与回填。 */
    List<Tag> findByIds(Collection<Long> ids);
}
