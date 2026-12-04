package com.daytrace.application.service;

import com.daytrace.application.dto.TagVO;
import com.daytrace.domain.repository.TagRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 标签查询用例（只读）。
 *
 * <p>标签的增删改归属运营模块，这里只提供"列出可选标签"给写日记的页面用。
 * 读与写分开之后，两个模块可以并行开发而不用抢同一个 Service。
 */
@Service
@RequiredArgsConstructor
public class TagApplicationService {

    private final TagRepository tagRepository;

    @Transactional(readOnly = true)
    public List<TagVO> listAll() {
        return tagRepository.findAll().stream().map(TagVO::of).toList();
    }
}
