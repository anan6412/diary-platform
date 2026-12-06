package com.daytrace.application.service;

import com.daytrace.application.dto.ReportVO;
import com.daytrace.application.port.ReportQueryPort;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReportListItem;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 举报用例（举报人视角）测试。
 *
 * <p>四个拒绝分支覆盖了举报入口的全部风险：举报自己、举报未公开内容、
 * 重复举报、目标不存在。这四条只要漏一条，都能被用来刷举报量。
 */
@ExtendWith(MockitoExtension.class)
class ReportApplicationServiceTest {

    private static final Long DIARY_ID = 10L;
    private static final Long AUTHOR_ID = 5L;
    private static final Long REPORTER_ID = 2L;

    @Mock
    private DiaryRepository diaryRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ReportQueryPort reportQueryPort;

    private ReportApplicationService service;

    private LoginUser reporter;

    @BeforeEach
    void setUp() {
        service = new ReportApplicationService(diaryRepository, reportRepository, reportQueryPort);
        reporter = new LoginUser(REPORTER_ID, "alice", List.of("USER"),
                List.of("report:create", "report:read:own"), "jti", 0L);
    }

    @Test
    @DisplayName("举报公开日记：落库并返回带日记标题的视图")
    void fileCreatesReport() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, true)));
        when(reportRepository.existsByDiaryAndReporter(DIARY_ID, REPORTER_ID)).thenReturn(false);
        when(reportRepository.save(any(Report.class))).thenAnswer(invocation -> {
            Report filed = invocation.getArgument(0);
            return Report.restore(99L, filed.getDiaryId(), filed.getReporterId(), filed.getReason(),
                    filed.getStatus(), null, null, null, LocalDateTime.now(), null);
        });
        when(reportQueryPort.findById(99L)).thenReturn(Optional.of(item(99L, "冬日窗边")));

        ReportVO vo = service.file(reporter, DIARY_ID, "  这篇大段抄袭站外文章  ");

        assertEquals(99L, vo.id());
        assertEquals("冬日窗边", vo.diaryTitle());
        ArgumentCaptor<Report> captor = ArgumentCaptor.forClass(Report.class);
        verify(reportRepository).save(captor.capture());
        assertEquals("这篇大段抄袭站外文章", captor.getValue().getReason());
    }

    @Test
    @DisplayName("不能举报自己的日记")
    void cannotReportOwnDiary() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, true, REPORTER_ID)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.file(reporter, DIARY_ID, "自己举报自己"));
        assertEquals(ErrorCode.CANNOT_REPORT_OWN_DIARY, e.getErrorCode());
        verify(reportRepository, never()).save(any());
    }

    @Test
    @DisplayName("草稿状态的日记不可举报")
    void cannotReportDraft() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.DRAFT, true)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.file(reporter, DIARY_ID, "看不太顺眼"));
        assertEquals(ErrorCode.DIARY_NOT_REPORTABLE, e.getErrorCode());
    }

    @Test
    @DisplayName("已发布但转为私密的日记不可举报")
    void cannotReportPrivateDiary() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, false)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.file(reporter, DIARY_ID, "看不太顺眼"));
        assertEquals(ErrorCode.DIARY_NOT_REPORTABLE, e.getErrorCode());
    }

    @Test
    @DisplayName("重复举报同一篇返回 40906")
    void cannotReportTwice() {
        when(diaryRepository.findById(DIARY_ID))
                .thenReturn(Optional.of(diary(DiaryStatus.PUBLISHED, true)));
        when(reportRepository.existsByDiaryAndReporter(DIARY_ID, REPORTER_ID)).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.file(reporter, DIARY_ID, "再次举报同一篇"));
        assertEquals(ErrorCode.DUPLICATE_REPORT, e.getErrorCode());
    }

    @Test
    @DisplayName("日记不存在时 404")
    void fileRequiresExistingDiary() {
        when(diaryRepository.findById(anyLong())).thenReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.file(reporter, 123L, "随便举报一个"));
        assertEquals(ErrorCode.DIARY_NOT_FOUND, e.getErrorCode());
    }

    @Test
    @DisplayName("我的举报：把读模型转成视图并保留分页信息")
    void listMineMapsPage() {
        when(reportQueryPort.search(any())).thenReturn(
                PageResult.of(List.of(item(1L, "标题一"), item(2L, "标题二")), 2L, 1L, 10L));

        PageResult<ReportVO> page = service.listMine(reporter, 1, 10, null);

        assertEquals(2, page.records().size());
        assertEquals(2L, page.total());
        assertEquals(1L, page.totalPages());
    }

    @Test
    @DisplayName("举报详情：只能看自己的")
    void detailOnlyOwn() {
        when(reportQueryPort.findById(1L)).thenReturn(Optional.of(item(1L, "标题一")));

        assertEquals(1L, service.detail(reporter, 1L).id());

        ReportListItem others = new ReportListItem(2L, DIARY_ID, "别人的", "PUBLISHED", AUTHOR_ID,
                999L, "别人", "理由", "PENDING", "待处理", null, null, null, null,
                LocalDateTime.now(), 1L);
        when(reportQueryPort.findById(2L)).thenReturn(Optional.of(others));
        assertEquals(ErrorCode.REPORT_NOT_OWNED,
                assertThrows(BusinessException.class, () -> service.detail(reporter, 2L)).getErrorCode());
    }

    @Test
    @DisplayName("举报详情：不存在时 404")
    void detailMissing() {
        when(reportQueryPort.findById(anyLong())).thenReturn(Optional.empty());
        assertEquals(ErrorCode.REPORT_NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.detail(reporter, 7L)).getErrorCode());
    }

    /* ---------------- 构造工具 ---------------- */

    private static Diary diary(DiaryStatus status, boolean publicVisible) {
        return diary(status, publicVisible, AUTHOR_ID);
    }

    private static Diary diary(DiaryStatus status, boolean publicVisible, Long authorId) {
        return Diary.restore(DIARY_ID, authorId, "冬日窗边", "正文内容", null, null,
                publicVisible, status, LocalDate.now(), 4, null, null, null);
    }

    private static ReportListItem item(Long id, String title) {
        return new ReportListItem(id, DIARY_ID, title, "PUBLISHED", AUTHOR_ID,
                REPORTER_ID, "alice", "这篇大段抄袭站外文章", "PENDING", "待处理",
                null, null, null, null, LocalDateTime.now(), 1L);
    }
}
