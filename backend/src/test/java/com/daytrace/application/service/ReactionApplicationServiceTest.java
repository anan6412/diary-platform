package com.daytrace.application.service;

import com.daytrace.application.dto.ReactionResultVO;
import com.daytrace.application.dto.ReactionStatsVO;
import com.daytrace.application.dto.ReactionVO;
import com.daytrace.application.port.ReactionQueryPort;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReactionListItem;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Reaction;
import com.daytrace.domain.model.ReactionType;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.domain.repository.ReactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 点赞/收藏用例测试。
 *
 * <p>断言集中在 toggle 的两种分支（新增 vs 取消）都真的落库、
 * 以及三条前置校验（日记存在、可互动、非本人互动）确实拦住非法请求。
 */
@ExtendWith(MockitoExtension.class)
class ReactionApplicationServiceTest {

    private static final Long DIARY_ID = 10L;
    private static final Long AUTHOR_ID = 1L;
    private static final Long USER_ID = 2L;

    @Mock
    private DiaryRepository diaryRepository;
    @Mock
    private ReactionRepository reactionRepository;
    @Mock
    private ReactionQueryPort reactionQueryPort;

    private ReactionApplicationService service;
    private LoginUser user;

    @BeforeEach
    void setUp() {
        service = new ReactionApplicationService(diaryRepository, reactionRepository, reactionQueryPort);
        user = new LoginUser(USER_ID, "bob", List.of("USER"),
                List.of("reaction:create", "reaction:read:own"), "jti", 0L);
    }

    @Test
    @DisplayName("toggle：首次点赞新增记录并返回 active=true 与最新统计")
    void toggleLikeCreates() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.of(publishedDiary()));
        when(reactionRepository.findByDiaryAndUserAndType(DIARY_ID, USER_ID, ReactionType.LIKE))
                .thenReturn(Optional.empty());
        when(reactionQueryPort.statsOfDiary(DIARY_ID, USER_ID))
                .thenReturn(new ReactionStatsVO(1, 0, true, false));

        ReactionResultVO result = service.toggle(user, DIARY_ID, "LIKE");

        ArgumentCaptor<Reaction> captor = ArgumentCaptor.forClass(Reaction.class);
        verify(reactionRepository).save(captor.capture());
        assertEquals(DIARY_ID, captor.getValue().getDiaryId());
        assertEquals(USER_ID, captor.getValue().getUserId());
        assertEquals(ReactionType.LIKE, captor.getValue().getType());
        assertTrue(result.active());
        assertEquals("LIKE", result.type());
        assertEquals(1, result.stats().likeCount());
        assertTrue(result.stats().liked());
    }

    @Test
    @DisplayName("toggle：再次点赞取消记录并返回 active=false")
    void toggleLikeCancels() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.of(publishedDiary()));
        Reaction existing = Reaction.restore(99L, DIARY_ID, USER_ID, ReactionType.LIKE, null);
        when(reactionRepository.findByDiaryAndUserAndType(DIARY_ID, USER_ID, ReactionType.LIKE))
                .thenReturn(Optional.of(existing));
        when(reactionQueryPort.statsOfDiary(DIARY_ID, USER_ID))
                .thenReturn(new ReactionStatsVO(0, 0, false, false));

        ReactionResultVO result = service.toggle(user, DIARY_ID, "LIKE");

        verify(reactionRepository).deleteById(99L);
        verify(reactionRepository, never()).save(any());
        assertFalse(result.active());
        assertEquals(0, result.stats().likeCount());
    }

    @Test
    @DisplayName("toggle：收藏与点赞互不影响，走各自类型")
    void toggleFavoriteUsesOwnType() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.of(publishedDiary()));
        when(reactionRepository.findByDiaryAndUserAndType(DIARY_ID, USER_ID, ReactionType.FAVORITE))
                .thenReturn(Optional.empty());
        when(reactionQueryPort.statsOfDiary(DIARY_ID, USER_ID))
                .thenReturn(new ReactionStatsVO(0, 1, false, true));

        ReactionResultVO result = service.toggle(user, DIARY_ID, "FAVORITE");

        ArgumentCaptor<Reaction> captor = ArgumentCaptor.forClass(Reaction.class);
        verify(reactionRepository).save(captor.capture());
        assertEquals(ReactionType.FAVORITE, captor.getValue().getType());
        assertEquals("FAVORITE", result.type());
        assertTrue(result.active());
    }

    @Test
    @DisplayName("toggle：日记不存在抛 DIARY_NOT_FOUND")
    void diaryNotFound() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.toggle(user, DIARY_ID, "LIKE"));
        assertEquals(ErrorCode.DIARY_NOT_FOUND, ex.getErrorCode());
        verify(reactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("toggle：非公开/未发布日记不可互动")
    void diaryNotAvailable() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.of(privateDiary()));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.toggle(user, DIARY_ID, "LIKE"));
        assertEquals(ErrorCode.REACTION_DIARY_NOT_AVAILABLE, ex.getErrorCode());
        verify(reactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("toggle：给自己的日记互动被领域层拒绝")
    void cannotInteractOwnDiary() {
        LoginUser owner = new LoginUser(AUTHOR_ID, "alice", List.of("USER"),
                List.of("reaction:create"), "jti", 0L);
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.of(publishedDiary()));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.toggle(owner, DIARY_ID, "LIKE"));
        assertEquals(ErrorCode.REACTION_NOT_ALLOWED_ON_OWN, ex.getErrorCode());
        verify(reactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("toggle：非法互动类型抛 REACTION_TYPE_INVALID")
    void invalidType() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.toggle(user, DIARY_ID, "SHARE"));
        assertEquals(ErrorCode.REACTION_TYPE_INVALID, ex.getErrorCode());
    }

    @Test
    @DisplayName("listMine：按类型筛选并转成 VO")
    void listMine() {
        ReactionListItem item = new ReactionListItem(1L, DIARY_ID, "我的日记", AUTHOR_ID,
                "LIKE", "点赞", null);
        when(reactionQueryPort.listByUser(USER_ID, "LIKE", 1, 20))
                .thenReturn(PageResult.of(List.of(item), 1, 1, 20));

        PageResult<ReactionVO> result = service.listMine(user, "LIKE", 1, 20);

        assertEquals(1, result.records().size());
        assertEquals("我的日记", result.records().get(0).diaryTitle());
        assertEquals("LIKE", result.records().get(0).type());
    }

    @Test
    @DisplayName("listMine：type 为 null 时查全部类型")
    void listMineAllTypes() {
        when(reactionQueryPort.listByUser(USER_ID, null, 1, 20))
                .thenReturn(PageResult.empty(1, 20));

        PageResult<ReactionVO> result = service.listMine(user, null, 1, 20);

        assertTrue(result.records().isEmpty());
        verify(reactionQueryPort).listByUser(USER_ID, null, 1, 20);
    }

    private static Diary publishedDiary() {
        return Diary.restore(DIARY_ID, AUTHOR_ID, "标题", "正文", null, null,
                true, DiaryStatus.PUBLISHED, LocalDate.now(), 2, null, null, null);
    }

    private static Diary privateDiary() {
        return Diary.restore(DIARY_ID, AUTHOR_ID, "标题", "正文", null, null,
                false, DiaryStatus.PRIVATE, LocalDate.now(), 2, null, null, null);
    }
}
