package com.daytrace.application.service;

import com.daytrace.application.dto.ReportVO;
import com.daytrace.application.event.ReportHandledEvent;
import com.daytrace.application.port.ReportQueryPort;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReportListItem;
import com.daytrace.application.query.ReportSearchQuery;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Report;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.domain.repository.ReportRepository;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 举报处理用例测试。
 *
 * <p>核心断言是三件"不能做"的事：不能处理自己的举报、没有下架权限时不能借举报删内容、
 * 日记已经不在公开状态时不能因为状态机异常把整笔处理回滚掉。
 * 前两条是越权，第三条是可用性 —— 三者出问题的方式完全不同。
 */
@ExtendWith(MockitoExtension.class)
class ReportHandleServiceTest {

    private static final Long REPORT_ID = 1L;
    private static final Long DIARY_ID = 10L;
    private static final Long REPORTER_ID = 2L;
    private static final Long REVIEWER_ID = 3L;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ReportQueryPort reportQueryPort;

    @Mock
    private DiaryRepository diaryRepository;

    @Mock
    private DiaryAuditService diaryAuditService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ReportHandleService service;

    private LoginUser reviewer;

    @BeforeEach
    void setUp() {
        service = new ReportHandleService(reportRepository, reportQueryPort, diaryRepository,
                diaryAuditService, eventPublisher);
        reviewer = new LoginUser(REVIEWER_ID, "reviewer", List.of("REVIEWER"),
                List.of("report:read:all", "report:handle", "diary:takedown"), "jti", 0L);
        lenient().when(reportQueryPort.findById(REPORT_ID)).thenReturn(Optional.of(item("ACCEPTED")));
    }

    @Test
    @DisplayName("判定成立：写入处理人、说明与结论，并发事件")
    void acceptHandlesReport() {
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(pendingReport()));

        ReportVO vo = service.accept(reviewer, REPORT_ID, "经核实确属违规", false);

        assertEquals("ACCEPTED", vo.status());
        ArgumentCaptor<Report> captor = ArgumentCaptor.forClass(Report.class);
        verify(reportRepository).save(captor.capture());
        assertEquals(REVIEWER_ID, captor.getValue().getHandledBy());
        assertEquals("经核实确属违规", captor.getValue().getHandleRemark());

        ArgumentCaptor<ReportHandledEvent> event = ArgumentCaptor.forClass(ReportHandledEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals("ACCEPTED", event.getValue().status());
        assertFalse(event.getValue().diaryTookDown(), "未要求下架时不应动日记");
        verify(diaryAuditService, never()).takedown(any(), anyLong(), anyString());
    }

    @Test
    @DisplayName("判定成立并联动下架：日记已发布时调用下架，事件标记已下架")
    void acceptWithTakedown() {
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(pendingReport()));
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED)));

        service.accept(reviewer, REPORT_ID, "确属抄袭", true);

        verify(diaryAuditService).takedown(reviewer, DIARY_ID, "举报成立：确属抄袭");
        ArgumentCaptor<ReportHandledEvent> event = ArgumentCaptor.forClass(ReportHandledEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertTrue(event.getValue().diaryTookDown());
    }

    @Test
    @DisplayName("请求下架但日记已转私密：只下结论，不再流转状态机")
    void acceptSkipsTakedownWhenDiaryNotPublished() {
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(pendingReport()));
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.of(diary(DiaryStatus.PRIVATE)));

        service.accept(reviewer, REPORT_ID, "确属抄袭", true);

        verify(diaryAuditService, never()).takedown(any(), anyLong(), anyString());
        ArgumentCaptor<ReportHandledEvent> event = ArgumentCaptor.forClass(ReportHandledEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertFalse(event.getValue().diaryTookDown());
    }

    @Test
    @DisplayName("请求下架但日记已删除：同样只下结论")
    void acceptSkipsTakedownWhenDiaryDeleted() {
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(pendingReport()));
        when(diaryRepository.findById(DIARY_ID)).thenReturn(Optional.empty());

        service.accept(reviewer, REPORT_ID, "确属抄袭", true);

        verify(diaryAuditService, never()).takedown(any(), anyLong(), anyString());
    }

    @Test
    @DisplayName("没有 diary:takedown 权限时不能借举报下架内容")
    void acceptRejectsTakedownWithoutPermission() {
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(pendingReport()));
        LoginUser operatorOnly = new LoginUser(9L, "operator", List.of("OPERATOR"),
                List.of("report:read:all", "report:handle"), "jti", 0L);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.accept(operatorOnly, REPORT_ID, "确属抄袭", true));
        assertEquals(ErrorCode.FORBIDDEN, e.getErrorCode());
        verify(reportRepository, never()).save(any());
    }

    @Test
    @DisplayName("不能处理自己提交的举报")
    void cannotHandleOwnReport() {
        Report own = Report.restore(REPORT_ID, DIARY_ID, REVIEWER_ID, "我举报的",
                null, null, null, null, LocalDateTime.now(), null);
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(own));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.accept(reviewer, REPORT_ID, "自己批自己", false));
        assertEquals(ErrorCode.CANNOT_HANDLE_OWN_REPORT, e.getErrorCode());
    }

    @Test
    @DisplayName("已处理的举报不能重复处理")
    void cannotHandleTwice() {
        Report handled = pendingReport().accept(REVIEWER_ID, "已处理过");
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(handled));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.reject(reviewer, REPORT_ID, "再判一次"));
        assertEquals(ErrorCode.REPORT_ALREADY_HANDLED, e.getErrorCode());
    }

    @Test
    @DisplayName("判定驳回：不碰日记")
    void rejectHandlesReport() {
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(pendingReport()));

        service.reject(reviewer, REPORT_ID, "未达到违规标准");

        ArgumentCaptor<Report> captor = ArgumentCaptor.forClass(Report.class);
        verify(reportRepository).save(captor.capture());
        assertEquals("REJECTED", captor.getValue().getStatus().name());
        verify(diaryRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("处理不存在的举报返回 404")
    void handleMissingReport() {
        when(reportRepository.findById(anyLong())).thenReturn(Optional.empty());
        assertEquals(ErrorCode.REPORT_NOT_FOUND,
                assertThrows(BusinessException.class,
                        () -> service.accept(reviewer, 8L, "查无此单", false)).getErrorCode());
    }

    @Test
    @DisplayName("队列默认只看待处理")
    void queueDefaultsToPending() {
        when(reportQueryPort.search(any())).thenReturn(PageResult.of(List.of(item("PENDING")), 1L, 1L, 10L));

        assertEquals(1, service.queue(1, 10, null).records().size());

        ArgumentCaptor<ReportSearchQuery> captor = ArgumentCaptor.forClass(ReportSearchQuery.class);
        verify(reportQueryPort).search(captor.capture());
        assertEquals("PENDING", captor.getValue().status());
        assertTrue(captor.getValue().isPendingOnly());
    }

    /* ---------------- 构造工具 ---------------- */

    private static Report pendingReport() {
        return Report.restore(REPORT_ID, DIARY_ID, REPORTER_ID, "这篇大段抄袭站外文章",
                null, null, null, null, LocalDateTime.now(), null);
    }

    private static Diary diary(DiaryStatus status) {
        return Diary.restore(DIARY_ID, 5L, "冬日窗边", "正文内容", null, null,
                true, status, LocalDate.now(), 4, null, null, null);
    }

    private static ReportListItem item(String status) {
        String label = switch (status) {
            case "ACCEPTED" -> "已成立";
            case "REJECTED" -> "已驳回";
            default -> "待处理";
        };
        return new ReportListItem(REPORT_ID, DIARY_ID, "冬日窗边", "PUBLISHED", 5L,
                REPORTER_ID, "alice", "这篇大段抄袭站外文章", status, label,
                "ACCEPTED".equals(status) ? REVIEWER_ID : null,
                "ACCEPTED".equals(status) ? "reviewer" : null,
                "ACCEPTED".equals(status) ? "经核实确属违规" : null,
                "ACCEPTED".equals(status) ? LocalDateTime.now() : null,
                LocalDateTime.now(), 1L);
    }
}
