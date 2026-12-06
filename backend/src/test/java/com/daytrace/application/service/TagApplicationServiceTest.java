package com.daytrace.application.service;

import com.daytrace.application.dto.TagVO;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.TagRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 标签只读用例测试。
 *
 * <p>只有一行逻辑，但值得单独测：标签选择器如果这里返回了 null，前端整页会白掉。
 */
@ExtendWith(MockitoExtension.class)
class TagApplicationServiceTest {

    @Mock
    private TagRepository tagRepository;

    @InjectMocks
    private TagApplicationService service;

    @Test
    @DisplayName("列出全部标签：只保留 id/name/color")
    void listAllMapsToVO() {
        when(tagRepository.findAll()).thenReturn(List.of(
                new Tag(1L, "日常", "#378ADD"),
                new Tag(2L, "冬日", "#F0993E")));

        List<TagVO> tags = service.listAll();

        assertEquals(2, tags.size());
        assertEquals("日常", tags.get(0).name());
        assertEquals("#F0993E", tags.get(1).color());
    }

    @Test
    @DisplayName("没有标签：返回空列表而不是 null")
    void listAllReturnsEmptyList() {
        when(tagRepository.findAll()).thenReturn(List.of());

        assertTrue(service.listAll().isEmpty());
    }
}
