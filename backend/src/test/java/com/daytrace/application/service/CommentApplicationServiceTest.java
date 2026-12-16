package com.daytrace.application.service;

import com.daytrace.application.dto.CommentVO;
import com.daytrace.application.event.CommentCreatedEvent;
import com.daytrace.application.port.CommentQueryPort;
import com.daytrace.application.query.CommentListItem;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Comment;
import com.daytrace.domain.model.CommentStatus;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.repository.CommentRepository;
import com.daytrace.domain.repository.DiaryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 评论用例测试。
 *
 * <p>覆盖入口的全部风险：评论不可公开内容、删别人的评论、重复隐藏、目标不存在。
 * 另验证发表成功后确实发了通知事件（事件内容对不对由监听器测试负责）。
 */
@ExtendWith(MockitoExtension.class)
class CommentApplicationServiceTest {

    private static final Long DIARY_ID = 10L;
    private static final Long DIARY_AUTHOR_ID = 5L;
    private static final Long COMMENTER_ID = 2L;
    private static final Long OTHER_ID = 7L;
    private static final Long COMMENT_ID = 99L;

    @Mock
    private DiaryRepository diaryRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private CommentQueryPort commentQueryPort;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private CommentApplicationService service;
    private LoginUser commenter;
    private LoginUser other;

    @BeforeEach
    void setUp() {
        service = new CommentApplicationService(
                diaryRepository, commentRepository, commentQueryPort, eventPublisher);
        commenter = user(COMMENTER_ID);
        other = user(OTHER_ID);
    }

    @Test
    @DisplayName("评论公开的日记：落库、发事件、返回视图")
    void createPublishesEvent() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, true)));
        when(commentRepository.save(any(Comment.class))).thenAnswer(invocation -> {
            Comment c = invocation.getArgument(0);
            return Comment.restore(COMMENT_ID, c.getDiaryId(), c.getAuthorId(), c.getContent(),
                    c.getStatus(), null, null, LocalDateTime.now(), null);
        });
        when(commentQueryPort.findById(COMMENT_ID, COMMENTER_ID))
                .thenReturn(Optional.of(item(COMMENT_ID, COMMENTER_ID, "写得真好")));

        CommentVO vo = service.create(commenter, DIARY_ID, "  写得真好  ");

        assertEquals(COMMENT_ID, vo.id());
        assertEquals("写得真好", vo.content());
        ArgumentCaptor<Comment> commentCaptor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(commentCaptor.capture());
        assertEquals("写得真好", commentCaptor.getValue().getContent());

        ArgumentCaptor<CommentCreatedEvent> eventCaptor =
                ArgumentCaptor.forClass(CommentCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(DIARY_AUTHOR_ID, eventCaptor.getValue().diaryAuthorId());
        assertEquals(COMMENTER_ID, eventCaptor.getValue().commentAuthorId());
    }

    @Test
    @DisplayName("评论不存在的日记：404，不落库")
    void createMissingDiaryRejected() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(commenter, DIARY_ID, "内容"));
        assertEquals(ErrorCode.DIARY_NOT_FOUND, ex.getErrorCode());
        verify(commentRepository, never()).save(any());
    }

    @Test
    @DisplayName("评论未公开/私密日记：409，不落库")
    void createNonPublicDiaryRejected() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, false)));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.create(commenter, DIARY_ID, "内容"));
        assertEquals(ErrorCode.COMMENT_DIARY_NOT_COMMENTABLE, ex.getErrorCode());
        verify(commentRepository, never()).save(any());
    }

    @Test
    @DisplayName("评论待审日记：409")
    void createPendingDiaryRejected() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PENDING, true)));

        assertThrows(BusinessException.class, () -> service.create(commenter, DIARY_ID, "内容"));
        verify(commentRepository, never()).save(any());
    }

    @Test
    @DisplayName("删除自己的评论：成功")
    void deleteOwnComment() {
        when(commentRepository.findById(COMMENT_ID))
                .thenReturn(Optional.of(visibleComment(COMMENTER_ID)));

        service.delete(commenter, COMMENT_ID);

        verify(commentRepository).deleteById(COMMENT_ID);
    }

    @Test
    @DisplayName("日记作者删除自己日记下的他人评论：成功")
    void deleteCommentOnOwnDiary() {
        Comment byOther = visibleComment(COMMENTER_ID);
        when(commentRepository.findById(COMMENT_ID)).thenReturn(Optional.of(byOther));
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, true)));

        service.delete(user(DIARY_AUTHOR_ID), COMMENT_ID);

        verify(commentRepository).deleteById(COMMENT_ID);
    }

    @Test
    @DisplayName("既非评论人也非日记作者删除：403，不删")
    void deleteOthersCommentRejected() {
        when(commentRepository.findById(COMMENT_ID))
                .thenReturn(Optional.of(visibleComment(COMMENTER_ID)));
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, true)));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.delete(other, COMMENT_ID));
        assertEquals(ErrorCode.COMMENT_NOT_OWNED, ex.getErrorCode());
        verify(commentRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除不存在的评论：404")
    void deleteMissingCommentRejected() {
        when(commentRepository.findById(COMMENT_ID)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.delete(commenter, COMMENT_ID));
        assertEquals(ErrorCode.COMMENT_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("隐藏评论：状态变 HIDDEN，记录隐藏人")
    void hideComment() {
        when(commentRepository.findById(COMMENT_ID))
                .thenReturn(Optional.of(visibleComment(COMMENTER_ID)));
        when(commentRepository.save(any(Comment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(commentQueryPort.findById(COMMENT_ID, OTHER_ID))
                .thenReturn(Optional.of(item(COMMENT_ID, COMMENTER_ID, "内容")));

        service.hide(other, COMMENT_ID);

        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(captor.capture());
        assertEquals(CommentStatus.HIDDEN, captor.getValue().getStatus());
        assertEquals(OTHER_ID, captor.getValue().getHiddenBy());
    }

    @Test
    @DisplayName("重复隐藏：409")
    void hideAlreadyHiddenRejected() {
        Comment hidden = Comment.restore(COMMENT_ID, DIARY_ID, COMMENTER_ID, "内容",
                CommentStatus.HIDDEN, OTHER_ID, LocalDateTime.now(), null, null);
        when(commentRepository.findById(COMMENT_ID)).thenReturn(Optional.of(hidden));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.hide(other, COMMENT_ID));
        assertEquals(ErrorCode.COMMENT_ALREADY_HIDDEN, ex.getErrorCode());
        verify(commentRepository, never()).save(any());
    }

    /* ---------------- 测试辅助 ---------------- */

    private static LoginUser user(Long id) {
        return new LoginUser(id, "user" + id, List.of("USER"),
                List.of("comment:create", "comment:delete:own", "comment:manage"), "jti", 0L);
    }

    private static Diary diary(DiaryStatus status, boolean publicVisible) {
        return Diary.restore(DIARY_ID, DIARY_AUTHOR_ID, "标题", "正文", null, null,
                publicVisible, status, LocalDate.now(), 2, null, null, null);
    }

    private static Comment visibleComment(Long authorId) {
        return Comment.restore(COMMENT_ID, DIARY_ID, authorId, "内容",
                CommentStatus.VISIBLE, null, null, LocalDateTime.now(), null);
    }

    private static CommentListItem item(Long id, Long authorId, String content) {
        return new CommentListItem(id, DIARY_ID, authorId, "作者", content,
                "VISIBLE", "可见", LocalDateTime.now(), true);
    }
}
