package com.daytrace.application.service;

import com.daytrace.application.command.DiaryCreateCommand;
import com.daytrace.application.command.DiaryUpdateCommand;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.event.DiaryStatusChangedEvent;
import com.daytrace.application.port.DiaryDetailCache;
import com.daytrace.application.port.DiaryQueryPort;
import com.daytrace.application.query.DiaryDetail;
import com.daytrace.application.query.DiaryListItem;
import com.daytrace.application.query.DiarySearchQuery;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryAction;
import com.daytrace.domain.model.DiaryAuditRecord;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Tag;
import com.daytrace.domain.repository.DiaryAuditRepository;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.domain.repository.DiaryTagRepository;
import com.daytrace.domain.repository.TagRepository;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 日记作者侧用例测试。
 *
 * <p>这个类守的是"能不能对自己的东西动手"：归属、可编辑状态、标签是否存在。
 * 与之配套的可见性规则（能不能看别人的）也在 {@link #detail} 相关用例里。
 *
 * <p>{@code allowedActions} 的过滤单独测：曾经出过一次把审核动作下发给作者的 bug，
 * 表现是作者看到「审核通过」按钮、点下去 403 —— 状态机本身没错，错在没按身份过滤。
 */
@ExtendWith(MockitoExtension.class)
class DiaryApplicationServiceTest {

    private static final Long DIARY_ID = 10L;
    private static final Long AUTHOR_ID = 1L;
    private static final Long OTHER_ID = 2L;
    private static final Long REVIEWER_ID = 3L;

    @Mock
    private DiaryRepository diaryRepository;

    @Mock
    private DiaryTagRepository diaryTagRepository;

    @Mock
    private DiaryAuditRepository auditRepository;

    @Mock
    private TagRepository tagRepository;

    @Mock
    private DiaryQueryPort diaryQueryPort;

    @Mock
    private DiaryDetailCache diaryDetailCache;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private DiaryApplicationService service;

    private LoginUser author;

    @BeforeEach
    void setUp() {
        service = new DiaryApplicationService(diaryRepository, diaryTagRepository, auditRepository,
                tagRepository, diaryQueryPort, diaryDetailCache, eventPublisher);
        author = new LoginUser(AUTHOR_ID, "alice", List.of("USER"),
                List.of("diary:create", "diary:update:own", "diary:delete:own", "diary:submit"), "jti", 0L);
    }

    /* ---------------- 新建 ---------------- */

    @Test
    @DisplayName("新建：不论是否勾选公开，落库都是草稿")
    void createAlwaysProducesDraft() {
        when(diaryRepository.save(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), DIARY_ID));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT, true)));

        DiaryDetailVO vo = service.create(author, new DiaryCreateCommand(
                "冬日窗边", "今天的风很冷", LocalDate.now(), true, List.of()));

        assertEquals("DRAFT", vo.status(), "勾了公开也只能是草稿，公开必须走审核");
        ArgumentCaptor<Diary> saved = ArgumentCaptor.forClass(Diary.class);
        verify(diaryRepository).save(saved.capture());
        assertEquals(DiaryStatus.DRAFT, saved.getValue().getStatus());
        assertTrue(saved.getValue().isPublicVisible(), "公开意愿要保留，提交时用得上");
        verify(tagRepository, never()).findByIds(any());
        verify(diaryTagRepository).replaceTags(DIARY_ID, List.of());
    }

    @Test
    @DisplayName("新建带标签：校验通过后覆盖式写入关联")
    void createWithTags() {
        List<Long> tagIds = List.of(1L, 2L);
        when(tagRepository.findByIds(any())).thenReturn(List.of(new Tag(1L, "日常", "#378ADD", null),
                new Tag(2L, "冬日", "#F0993E", null)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), DIARY_ID));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT, true, tagIds)));

        DiaryDetailVO vo = service.create(author, new DiaryCreateCommand(
                "冬日窗边", "今天的风很冷", LocalDate.now(), true, tagIds));

        assertEquals(2, vo.tags().size());
        verify(diaryTagRepository).replaceTags(DIARY_ID, tagIds);
    }

    @Test
    @DisplayName("提交了不存在的标签：404，不静默丢弃，也不落库")
    void createRejectsUnknownTag() {
        when(tagRepository.findByIds(any())).thenReturn(List.of(new Tag(1L, "日常", "#378ADD", null)));

        BusinessException e = assertThrows(BusinessException.class, () -> service.create(author,
                new DiaryCreateCommand("冬日窗边", "今天的风很冷", LocalDate.now(), true, List.of(1L, 99L))));

        assertEquals(ErrorCode.TAG_NOT_FOUND, e.getErrorCode());
        assertTrue(e.getMessage().contains("99"));
        verify(diaryRepository, never()).save(any());
    }

    /* ---------------- 编辑与删除 ---------------- */

    @Test
    @DisplayName("编辑：覆盖标题正文并重设标签")
    void updateRewritesContent() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT, false)));

        service.update(author, new DiaryUpdateCommand(DIARY_ID, "改过的标题", "改过的正文",
                LocalDate.now(), false, List.of()));

        ArgumentCaptor<Diary> saved = ArgumentCaptor.forClass(Diary.class);
        verify(diaryRepository).save(saved.capture());
        assertEquals("改过的标题", saved.getValue().getTitle());
        verify(diaryTagRepository).replaceTags(DIARY_ID, List.of());
    }

    @Test
    @DisplayName("编辑别人写的日记：403")
    void updateRejectsOtherAuthor() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, OTHER_ID, DiaryStatus.DRAFT)));

        BusinessException e = assertThrows(BusinessException.class, () -> service.update(author,
                new DiaryUpdateCommand(DIARY_ID, "改", "正文", LocalDate.now(), false, List.of())));

        assertEquals(ErrorCode.DIARY_NOT_OWNED, e.getErrorCode());
        verify(diaryRepository, never()).save(any());
    }

    @Test
    @DisplayName("编辑不存在的日记：404 而不是 403，避免暴露归属")
    void updateRejectsMissingDiary() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.empty());

        assertEquals(ErrorCode.DIARY_NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(author, new DiaryUpdateCommand(DIARY_ID, "改", "正文",
                        LocalDate.now(), false, List.of()))).getErrorCode());
    }

    @Test
    @DisplayName("审核中的日记不能编辑：409，要求先撤回")
    void updateRejectsPendingDiary() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING)));

        BusinessException e = assertThrows(BusinessException.class, () -> service.update(author,
                new DiaryUpdateCommand(DIARY_ID, "换稿", "换掉审核员正在看的内容",
                        LocalDate.now(), true, List.of())));

        assertEquals(ErrorCode.ILLEGAL_STATE_TRANSITION, e.getErrorCode());
        verify(diaryRepository, never()).save(any());
    }

    @Test
    @DisplayName("删除：逻辑删除，且不限制状态")
    void deleteSoftDeletesPublishedDiary() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED)));

        service.delete(author, DIARY_ID);

        verify(diaryRepository).softDelete(DIARY_ID);
    }

    @Test
    @DisplayName("删除别人的日记：403")
    void deleteRejectsOtherAuthor() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, OTHER_ID, DiaryStatus.DRAFT)));

        assertEquals(ErrorCode.DIARY_NOT_OWNED, assertThrows(BusinessException.class,
                () -> service.delete(author, DIARY_ID)).getErrorCode());
        verify(diaryRepository, never()).softDelete(anyLong());
    }

    /* ---------------- 状态流转 ---------------- */

    @Test
    @DisplayName("提交审核：草稿 → 待审核，写流水并发事件")
    void submitWritesAuditAndEvent() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING, true)));

        service.submit(author, DIARY_ID);

        ArgumentCaptor<DiaryAuditRecord> audit = ArgumentCaptor.forClass(DiaryAuditRecord.class);
        verify(auditRepository).append(audit.capture());
        assertEquals(DiaryStatus.DRAFT, audit.getValue().fromStatus());
        assertEquals(DiaryStatus.PENDING, audit.getValue().toStatus());
        assertEquals(DiaryAction.SUBMIT, audit.getValue().action());
        assertEquals("USER", audit.getValue().operatorRole());

        ArgumentCaptor<DiaryStatusChangedEvent> event = ArgumentCaptor.forClass(DiaryStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(DiaryStatus.PENDING, event.getValue().toStatus());
        assertEquals(AUTHOR_ID, event.getValue().authorId());
    }

    @Test
    @DisplayName("撤回申请：待审核 → 草稿")
    void withdrawReturnsToDraft() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT, false)));

        service.withdraw(author, DIARY_ID);

        ArgumentCaptor<Diary> saved = ArgumentCaptor.forClass(Diary.class);
        verify(diaryRepository).save(saved.capture());
        assertEquals(DiaryStatus.DRAFT, saved.getValue().getStatus());
    }

    @Test
    @DisplayName("作者收回：已发布 → 私密")
    void unpublishMakesPrivate() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PRIVATE, false)));

        service.unpublish(author, DIARY_ID);

        ArgumentCaptor<Diary> saved = ArgumentCaptor.forClass(Diary.class);
        verify(diaryRepository).save(saved.capture());
        assertEquals(DiaryStatus.PRIVATE, saved.getValue().getStatus());
    }

    @Test
    @DisplayName("已发布的日记不能再提交：409，流水一条不写")
    void submitRejectsIllegalTransition() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED)));

        assertEquals(ErrorCode.ILLEGAL_STATE_TRANSITION, assertThrows(BusinessException.class,
                () -> service.submit(author, DIARY_ID)).getErrorCode());
        verify(auditRepository, never()).append(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("别人的日记不能提交：403")
    void submitRejectsOtherAuthor() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, OTHER_ID, DiaryStatus.DRAFT)));

        assertEquals(ErrorCode.DIARY_NOT_OWNED, assertThrows(BusinessException.class,
                () -> service.submit(author, DIARY_ID)).getErrorCode());
    }

    /* ---------------- 详情与可见性 ---------------- */

    @Test
    @DisplayName("作者看自己的草稿：可见，动作只有提交")
    void detailOfOwnDraft() {
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT, false)));

        DiaryDetailVO vo = service.detail(author, DIARY_ID);

        assertEquals("DRAFT", vo.status());
        assertEquals("草稿", vo.statusLabel());
        assertEquals(List.of("SUBMIT"), vo.allowedActions());
    }

    @Test
    @DisplayName("有 diary:read:all 的审核员看草稿：可见，但动作里不含审核项（草稿无从审起）")
    void detailForAuditorOnDraft() {
        LoginUser auditor = new LoginUser(REVIEWER_ID, "reviewer", List.of("REVIEWER"),
                List.of("diary:read:all", "diary:audit"), "jti", 0L);
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT, false)));

        DiaryDetailVO vo = service.detail(auditor, DIARY_ID);

        assertEquals(List.of(), vo.allowedActions());
    }

    @Test
    @DisplayName("普通用户看别人已发布的公开日记：可见，且不出现任何操作按钮")
    void detailOfPublicDiaryForStranger() {
        LoginUser stranger = new LoginUser(OTHER_ID, "bob", List.of("USER"), List.of("diary:read:public"), "jti", 0L);
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED, true)));

        DiaryDetailVO vo = service.detail(stranger, DIARY_ID);

        assertEquals("PUBLISHED", vo.status());
        assertEquals(List.of(), vo.allowedActions(), "既不是作者也没有审核权限，不应该有动作");
    }

    @Test
    @DisplayName("普通用户看别人的草稿：403")
    void detailRejectsInvisibleDiary() {
        LoginUser stranger = new LoginUser(OTHER_ID, "bob", List.of("USER"), List.of(), "jti", 0L);
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.DRAFT, false)));

        assertEquals(ErrorCode.DIARY_NOT_VISIBLE, assertThrows(BusinessException.class,
                () -> service.detail(stranger, DIARY_ID)).getErrorCode());
    }

    @Test
    @DisplayName("已发布但作者收回了公开意愿：按私密处理，对外不可见")
    void detailTreatsUnpublishedDiaryAsPrivate() {
        LoginUser stranger = new LoginUser(OTHER_ID, "bob", List.of("USER"), List.of(), "jti", 0L);
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED, false)));

        assertEquals(ErrorCode.DIARY_NOT_VISIBLE, assertThrows(BusinessException.class,
                () -> service.detail(stranger, DIARY_ID)).getErrorCode());
    }

    @Test
    @DisplayName("详情不存在：404")
    void detailOfMissingDiary() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.empty());

        assertEquals(ErrorCode.DIARY_NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.detail(author, DIARY_ID)).getErrorCode());
    }

    /* ---------------- 列表 ---------------- */

    @Test
    @DisplayName("我的日记：查询强制带作者，前端改参数看不到别人的")
    void listOwnForcesAuthorFilter() {
        when(diaryQueryPort.search(any())).thenReturn(
                PageResult.of(List.of(listItem(DiaryStatus.DRAFT)), 1L, 1L, 10L));

        PageResult<DiarySummaryVO> result = service.listOwn(author, 1, 10, "冬日", "DRAFT", 5L);

        assertEquals(1, result.records().size());
        assertEquals("草稿", result.records().get(0).statusLabel());

        ArgumentCaptor<DiarySearchQuery> query = ArgumentCaptor.forClass(DiarySearchQuery.class);
        verify(diaryQueryPort).search(query.capture());
        assertEquals(AUTHOR_ID, query.getValue().authorId());
        assertEquals("DRAFT", query.getValue().status());
        assertEquals(5L, query.getValue().tagId());
        assertEquals("冬日", query.getValue().keyword());
    }

    @Test
    @DisplayName("公开流：状态固定为已发布，忽略 authorId")
    void publicFeedPinsPublishedStatus() {
        when(diaryQueryPort.search(any())).thenReturn(
                PageResult.of(List.of(listItem(DiaryStatus.PUBLISHED)), 1L, 2L, 10L));

        PageResult<DiarySummaryVO> result = service.publicFeed(2, 10, null, null);

        assertEquals(1L, result.total());
        assertEquals(2L, result.page());

        ArgumentCaptor<DiarySearchQuery> query = ArgumentCaptor.forClass(DiarySearchQuery.class);
        verify(diaryQueryPort).search(query.capture());
        assertEquals("PUBLISHED", query.getValue().status());
        assertEquals(null, query.getValue().authorId());
        assertEquals("PUBLIC", query.getValue().scope().name());
    }

    /* ---------------- 构造工具 ---------------- */

    private static Diary diary(Long id, Long authorId, DiaryStatus status) {
        return Diary.restore(id, authorId, "冬日窗边", "今天的风很冷", null, null,
                true, status, LocalDate.now(), 6, null, null, null);
    }

    static Diary withId(Diary diary, Long id) {
        return Diary.restore(id, diary.getAuthorId(), diary.getTitle(), diary.getContent(),
                diary.getSummary(), diary.getMood(), diary.isPublicVisible(), diary.getStatus(),
                diary.getDiaryDate(), diary.getWordCount(), diary.getPublishedAt(),
                diary.getCreatedAt(), diary.getUpdatedAt());
    }

    private static DiaryDetail detail(Long id, Long authorId, DiaryStatus status, boolean publicVisible) {
        return detail(id, authorId, status, publicVisible, List.of());
    }

    private static DiaryDetail detail(Long id, Long authorId, DiaryStatus status, boolean publicVisible,
                                     List<Long> tagIds) {
        List<Tag> tags = tagIds.stream().map(tagId -> new Tag(tagId, "标签" + tagId, "#378ADD", null)).toList();
        return new DiaryDetail(id, authorId, "冬日窗边", "今天的风很冷", null, null,
                status.name(), publicVisible, LocalDate.now(), 6, tags, null, LocalDateTime.now(), null);
    }

    private static DiaryListItem listItem(DiaryStatus status) {
        return new DiaryListItem(DIARY_ID, "冬日窗边", "今天的风很冷", null, status.name(), true,
                LocalDate.now(), 6, List.of(new Tag(1L, "日常", "#378ADD", null)), null,
                LocalDateTime.now(), null);
    }
}
