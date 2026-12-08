package com.daytrace.application.service;

import com.daytrace.application.dto.DiaryAuditRecordVO;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.event.DiaryStatusChangedEvent;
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
 * 日记审核用例测试。
 *
 * <p>审核侧没有归属校验，取而代之的是一条反向约束：不能审自己的日记。
 * 这条规则如果失效，一个既写日记又有审核权限的账号就能自己放行自己，
 * 整条人工审核链路等于不存在 —— 所以它是这里第一个要测的。
 */
@ExtendWith(MockitoExtension.class)
class DiaryAuditServiceTest {

    private static final Long DIARY_ID = 10L;
    private static final Long AUTHOR_ID = 2L;
    private static final Long REVIEWER_ID = 3L;

    @Mock
    private DiaryRepository diaryRepository;

    @Mock
    private DiaryAuditRepository auditRepository;

    @Mock
    private DiaryQueryPort diaryQueryPort;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private DiaryAuditService service;

    private LoginUser reviewer;

    @BeforeEach
    void setUp() {
        service = new DiaryAuditService(diaryRepository, auditRepository, diaryQueryPort, eventPublisher);
        reviewer = new LoginUser(REVIEWER_ID, "reviewer", List.of("REVIEWER"),
                List.of("diary:read:all", "diary:audit", "diary:takedown"), "jti", 0L);
    }

    /* ---------------- 队列与详情 ---------------- */

    @Test
    @DisplayName("待审队列：只查待审核，按提交时间从早到晚")
    void pendingQueueQueriesOnlyPending() {
        when(diaryQueryPort.search(any())).thenReturn(
                PageResult.of(List.of(listItem(DiaryStatus.PENDING)), 1L, 1L, 10L));

        PageResult<DiarySummaryVO> result = service.pendingQueue(1, 10, "冬日");

        assertEquals(1, result.records().size());
        assertEquals("待审核", result.records().get(0).statusLabel());

        ArgumentCaptor<DiarySearchQuery> query = ArgumentCaptor.forClass(DiarySearchQuery.class);
        verify(diaryQueryPort).search(query.capture());
        assertEquals("PENDING", query.getValue().status());
        assertEquals("PENDING", query.getValue().scope().name());
    }

    @Test
    @DisplayName("审核台详情：待审内容给出通过/驳回两个按钮")
    void detailExposesAuditActions() {
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING, true)));

        DiaryDetailVO vo = service.detail(reviewer, DIARY_ID);

        assertEquals(List.of("APPROVE", "REJECT"), vo.allowedActions());
    }

    @Test
    @DisplayName("只有 diary:audit 没有 diary:takedown：已发布日记上不出现下架按钮")
    void detailHidesTakedownWithoutPermission() {
        LoginUser auditorOnly = new LoginUser(REVIEWER_ID, "reviewer", List.of("REVIEWER"),
                List.of("diary:audit"), "jti", 0L);
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED, true)));

        DiaryDetailVO vo = service.detail(auditorOnly, DIARY_ID);

        assertEquals(List.of(), vo.allowedActions());
    }

    @Test
    @DisplayName("有下架权限的审核员看已发布日记：只出现强制下架")
    void detailExposesTakedownOnPublished() {
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED, true)));

        assertEquals(List.of("TAKEDOWN"), service.detail(reviewer, DIARY_ID).allowedActions());
    }

    /* ---------------- 通过 / 驳回 / 下架 ---------------- */

    @Test
    @DisplayName("审核通过：待审核 → 已发布，记流水、发事件、记审核员身份")
    void approvePublishesDiary() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED, true)));

        DiaryDetailVO vo = service.approve(reviewer, DIARY_ID, "内容健康");

        assertEquals("PUBLISHED", vo.status());

        ArgumentCaptor<DiaryAuditRecord> audit = ArgumentCaptor.forClass(DiaryAuditRecord.class);
        verify(auditRepository).append(audit.capture());
        assertEquals(DiaryStatus.PENDING, audit.getValue().fromStatus());
        assertEquals(DiaryStatus.PUBLISHED, audit.getValue().toStatus());
        assertEquals(DiaryAction.APPROVE, audit.getValue().action());
        assertEquals("REVIEWER", audit.getValue().operatorRole());
        assertEquals("内容健康", audit.getValue().remark());

        ArgumentCaptor<DiaryStatusChangedEvent> event = ArgumentCaptor.forClass(DiaryStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(AUTHOR_ID, event.getValue().authorId(), "事件要发给作者，不是审核员");
        assertEquals(REVIEWER_ID, event.getValue().operatorId());
    }

    @Test
    @DisplayName("管理员代审：流水记 ADMIN，而不是伪装成 REVIEWER")
    void approveRecordsActualOperatorRole() {
        LoginUser admin = new LoginUser(9L, "admin", List.of("ADMIN"),
                List.of("diary:audit", "diary:takedown"), "jti", 0L);
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED, true)));

        service.approve(admin, DIARY_ID, null);

        ArgumentCaptor<DiaryAuditRecord> audit = ArgumentCaptor.forClass(DiaryAuditRecord.class);
        verify(auditRepository).append(audit.capture());
        assertEquals("ADMIN", audit.getValue().operatorRole());
    }

    @Test
    @DisplayName("驳回必须写理由：空理由 400，且不碰数据库")
    void rejectRequiresReason() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.reject(reviewer, DIARY_ID, "   "));

        assertEquals(ErrorCode.REJECT_REASON_REQUIRED, e.getErrorCode());
        verify(diaryRepository, never()).findById(anyLong());
        verify(auditRepository, never()).append(any());
    }

    @Test
    @DisplayName("驳回：待审核 → 已驳回，理由进流水")
    void rejectWritesReason() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.REJECTED, false)));

        DiaryDetailVO vo = service.reject(reviewer, DIARY_ID, " 涉及他人隐私 ");

        assertEquals("REJECTED", vo.status());
        ArgumentCaptor<DiaryAuditRecord> audit = ArgumentCaptor.forClass(DiaryAuditRecord.class);
        verify(auditRepository).append(audit.capture());
        assertEquals(DiaryStatus.REJECTED, audit.getValue().toStatus());
        assertEquals("涉及他人隐私", audit.getValue().remark(), "理由要 trim 后落库");
    }

    @Test
    @DisplayName("强制下架：已发布 → 已下架（终态）")
    void takedownEndsLifecycle() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED)));
        when(diaryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.TAKEN_DOWN, false)));

        DiaryDetailVO vo = service.takedown(reviewer, DIARY_ID, "含有违规引流内容");

        assertEquals("TAKEN_DOWN", vo.status());
        ArgumentCaptor<Diary> saved = ArgumentCaptor.forClass(Diary.class);
        verify(diaryRepository).save(saved.capture());
        assertEquals(DiaryStatus.TAKEN_DOWN, saved.getValue().getStatus());
    }

    @Test
    @DisplayName("待审核的内容不能直接下架：409，状态机挡住")
    void takedownRejectsPendingDiary() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, AUTHOR_ID, DiaryStatus.PENDING)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.takedown(reviewer, DIARY_ID, "先下架再说"));

        assertEquals(ErrorCode.ILLEGAL_STATE_TRANSITION, e.getErrorCode());
        verify(diaryRepository, never()).save(any());
        verify(auditRepository, never()).append(any());
    }

    @Test
    @DisplayName("不能审核自己提交的日记：403")
    void cannotAuditOwnDiary() {
        LoginUser selfAuditor = new LoginUser(REVIEWER_ID, "reviewer", List.of("REVIEWER"),
                List.of("diary:audit"), "jti", 0L);
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DIARY_ID, REVIEWER_ID, DiaryStatus.PENDING)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.approve(selfAuditor, DIARY_ID, "自己批自己"));

        assertEquals(ErrorCode.CANNOT_AUDIT_OWN_DIARY, e.getErrorCode());
        verify(diaryRepository, never()).save(any());
    }

    @Test
    @DisplayName("审核不存在的日记：404")
    void auditMissingDiary() {
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.empty());

        assertEquals(ErrorCode.DIARY_NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.approve(reviewer, DIARY_ID, null)).getErrorCode());
    }

    /* ---------------- 流水 ---------------- */

    @Test
    @DisplayName("审核流水：按时间正序返回，动作带中文名")
    void recordsMapToTimeline() {
        when(diaryQueryPort.findDetail(DIARY_ID))
                .thenReturn(Optional.of(detail(DIARY_ID, AUTHOR_ID, DiaryStatus.PUBLISHED, true)));
        when(auditRepository.findByDiaryId(DIARY_ID)).thenReturn(List.of(
                new DiaryAuditRecord(1L, DIARY_ID, DiaryStatus.DRAFT, DiaryStatus.PENDING,
                        DiaryAction.SUBMIT, AUTHOR_ID, "USER", null, LocalDateTime.now()),
                new DiaryAuditRecord(2L, DIARY_ID, DiaryStatus.PENDING, DiaryStatus.PUBLISHED,
                        DiaryAction.APPROVE, REVIEWER_ID, "REVIEWER", "内容健康", LocalDateTime.now())));

        List<DiaryAuditRecordVO> records = service.records(DIARY_ID);

        assertEquals(2, records.size());
        assertEquals("submit", records.get(0).action());
        assertEquals("提交审核", records.get(0).actionLabel());
        assertEquals("approve", records.get(1).action());
        assertEquals("PUBLISHED", records.get(1).toStatus());
        assertEquals(null, records.get(0).remark());
    }

    @Test
    @DisplayName("查不存在日记的流水：404，不返回空列表")
    void recordsOfMissingDiary() {
        when(diaryQueryPort.findDetail(DIARY_ID)).thenReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class, () -> service.records(DIARY_ID));
        assertEquals(ErrorCode.DIARY_NOT_FOUND, e.getErrorCode());
        assertTrue(e.getMessage().contains("日记"));
        verify(auditRepository, never()).findByDiaryId(anyLong());
    }

    /* ---------------- 构造工具 ---------------- */

    private static Diary diary(Long id, Long authorId, DiaryStatus status) {
        return Diary.restore(id, authorId, "冬日窗边", "今天的风很冷", null, null,
                true, status, LocalDate.now(), 6, null, null, null);
    }

    private static DiaryDetail detail(Long id, Long authorId, DiaryStatus status, boolean publicVisible) {
        return new DiaryDetail(id, authorId, "冬日窗边", "今天的风很冷", null, null,
                status.name(), publicVisible, LocalDate.now(), 6,
                List.of(new Tag(1L, "日常", "#378ADD", null)), null, LocalDateTime.now(), null);
    }

    private static DiaryListItem listItem(DiaryStatus status) {
        return new DiaryListItem(DIARY_ID, "冬日窗边", "今天的风很冷", null, status.name(), true,
                LocalDate.now(), 6, List.of(), null, LocalDateTime.now(), null);
    }
}
