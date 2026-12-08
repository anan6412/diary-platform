package com.daytrace.application.service;

import com.daytrace.application.dto.TagVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.DiaryTagRepository;
import com.daytrace.domain.repository.TagRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 标签用例测试。
 *
 * <p>读只有两行，但写操作有三个容易漏的点，各有一组用例盯着：
 * <ol>
 *   <li>重名判断查的是"含已删除"的全集（唯一索引不含 deleted 列）；</li>
 *   <li>改名时要排除自己，否则"只改颜色不改名字"会被自己拦住；</li>
 *   <li>删除必须先清关联，否则 soft delete 之后 diary_tag 里留孤儿行。</li>
 * </ol>
 */
@ExtendWith(MockitoExtension.class)
class TagApplicationServiceTest {

    private static final LoginUser OPERATOR =
            new LoginUser(9L, "operator", List.of("OPERATOR"), List.of("tag:manage"), "jti-1", 0L);

    @Mock
    private TagRepository tagRepository;

    @Mock
    private DiaryTagRepository diaryTagRepository;

    @InjectMocks
    private TagApplicationService service;

    @Nested
    @DisplayName("读取")
    class Read {

        @Test
        @DisplayName("列出全部标签：只保留 id/name/color")
        void listAllMapsToVO() {
            when(tagRepository.findAll()).thenReturn(List.of(
                    new Tag(1L, "日常", "#378ADD", null),
                    new Tag(2L, "冬日", "#F0993E", null)));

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

    @Nested
    @DisplayName("新建")
    class Create {

        @Test
        @DisplayName("正常新建：创建人取登录用户，名字与颜色规范化后落库")
        void createsWithNormalizedValues() {
            when(tagRepository.existsByName("日常")).thenReturn(false);
            when(tagRepository.save(any(Tag.class)))
                    .thenReturn(new Tag(7L, "日常", "#378ADD", 9L));

            TagVO vo = service.create(OPERATOR, "  日常  ", "#378add");

            assertEquals(7L, vo.id());
            assertEquals("日常", vo.name());
            assertEquals("#378ADD", vo.color());

            ArgumentCaptor<Tag> captor = ArgumentCaptor.forClass(Tag.class);
            verify(tagRepository).save(captor.capture());
            Tag saved = captor.getValue();
            assertNull(saved.id(), "新建时 id 必须为空，交给自增主键");
            assertEquals("日常", saved.name(), "前后空格要 trim");
            assertEquals("#378ADD", saved.color(), "颜色统一转大写");
            assertEquals(9L, saved.createdBy(), "创建人来自登录态，不信任前端");
        }

        @Test
        @DisplayName("颜色留空：允许，落库为 null")
        void allowsNullColor() {
            when(tagRepository.existsByName("随记")).thenReturn(false);
            when(tagRepository.save(any(Tag.class)))
                    .thenReturn(new Tag(8L, "随记", null, 9L));

            assertNull(service.create(OPERATOR, "随记", "  ").color());
        }

        @Test
        @DisplayName("重名：抛 40910，且不落库")
        void rejectsDuplicateName() {
            when(tagRepository.existsByName("日常")).thenReturn(true);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create(OPERATOR, "日常", null));

            assertEquals(ErrorCode.TAG_NAME_EXISTS, ex.getErrorCode());
            verify(tagRepository, never()).save(any());
        }

        @Test
        @DisplayName("空白名字：领域层拦截，不查库也不落库")
        void rejectsBlankName() {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create(OPERATOR, "   ", null));

            assertEquals(ErrorCode.VALIDATION_ERROR, ex.getErrorCode());
            verify(tagRepository, never()).existsByName(any());
            verify(tagRepository, never()).save(any());
        }

        @Test
        @DisplayName("名字超过 30 字：领域层拦截")
        void rejectsTooLongName() {
            String longName = "标".repeat(31);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create(OPERATOR, longName, null));

            assertEquals(ErrorCode.VALIDATION_ERROR, ex.getErrorCode());
            verify(tagRepository, never()).save(any());
        }

        @Test
        @DisplayName("颜色格式非法：领域层拦截（DTO 注解之外的第二道防线）")
        void rejectsIllegalColor() {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.create(OPERATOR, "日常", "red"));

            assertEquals(ErrorCode.VALIDATION_ERROR, ex.getErrorCode());
            verify(tagRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("修改")
    class Update {

        @Test
        @DisplayName("正常改名：ID 不变，创建人不被覆盖")
        void renamesKeepingIdentity() {
            when(tagRepository.findById(1L)).thenReturn(Optional.of(new Tag(1L, "日常", "#378ADD", 9L)));
            when(tagRepository.existsByNameExcept("生活", 1L)).thenReturn(false);

            TagVO vo = service.update(1L, "生活", "#378ADD");

            assertEquals(1L, vo.id());
            assertEquals("生活", vo.name());

            ArgumentCaptor<Tag> captor = ArgumentCaptor.forClass(Tag.class);
            verify(tagRepository).save(captor.capture());
            assertEquals(1L, captor.getValue().id());
            assertEquals(9L, captor.getValue().createdBy());
        }

        @Test
        @DisplayName("标签不存在：40404")
        void rejectsMissingTag() {
            when(tagRepository.findById(99L)).thenReturn(Optional.empty());

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.update(99L, "生活", null));

            assertEquals(ErrorCode.TAG_NOT_FOUND, ex.getErrorCode());
        }

        @Test
        @DisplayName("改成别人已占用的名字：40910")
        void rejectsNameTakenByAnother() {
            when(tagRepository.findById(1L)).thenReturn(Optional.of(new Tag(1L, "日常", "#378ADD", 9L)));
            when(tagRepository.existsByNameExcept("冬日", 1L)).thenReturn(true);

            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.update(1L, "冬日", null));

            assertEquals(ErrorCode.TAG_NAME_EXISTS, ex.getErrorCode());
            verify(tagRepository, never()).save(any());
        }

        @Test
        @DisplayName("只改颜色、名字不动：不能被自己拦住")
        void allowsSameNameOnSelf() {
            when(tagRepository.findById(1L)).thenReturn(Optional.of(new Tag(1L, "日常", "#378ADD", 9L)));
            when(tagRepository.existsByNameExcept("日常", 1L)).thenReturn(false);

            TagVO vo = service.update(1L, "日常", "#F0993E");

            assertEquals("#F0993E", vo.color());
            verify(tagRepository).save(any(Tag.class));
        }
    }

    @Nested
    @DisplayName("删除")
    class Delete {

        @Test
        @DisplayName("先清日记关联再软删除，顺序不能反")
        void removesLinksBeforeSoftDelete() {
            when(tagRepository.findById(1L)).thenReturn(Optional.of(new Tag(1L, "日常", "#378ADD", 9L)));
            when(diaryTagRepository.removeByTagId(1L)).thenReturn(3);

            service.delete(1L);

            var order = org.mockito.Mockito.inOrder(diaryTagRepository, tagRepository);
            order.verify(diaryTagRepository).removeByTagId(eq(1L));
            order.verify(tagRepository).deleteById(eq(1L));
        }

        @Test
        @DisplayName("标签不存在：40404，不清关联")
        void rejectsMissingTag() {
            when(tagRepository.findById(99L)).thenReturn(Optional.empty());

            BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(99L));

            assertEquals(ErrorCode.TAG_NOT_FOUND, ex.getErrorCode());
            verify(diaryTagRepository, never()).removeByTagId(any());
            verify(tagRepository, never()).deleteById(any());
        }
    }
}
