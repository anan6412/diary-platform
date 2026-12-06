package com.daytrace.application.service;

import com.daytrace.application.dto.ReportVO;
import com.daytrace.application.port.ReportQueryPort;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.ReportListItem;
import com.daytrace.application.query.ReportSearchQuery;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Diary;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Report;
import com.daytrace.domain.repository.DiaryRepository;
import com.daytrace.domain.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 举报用例（举报人视角）。
 *
 * <p>三条业务规则，顺序不能换：
 * <ol>
 *   <li><b>日记存在吗</b> —— 不存在直接 404，不泄露"这篇存在但你看不到"；</li>
 *   <li><b>是不是自己的</b> —— 是则 403，堵住"自己举报自己"造记录的路；</li>
 *   <li><b>能不能举报</b> —— 只有已发布且公开的内容可举报；最后才判重复。</li>
 * </ol>
 *
 * <p>「重复举报」放在最后判，是因为它对用户的意义最轻：先告诉他"这篇不归你举报"，
 * 比先告诉他"你举报过了"更有用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportApplicationService {

    private final DiaryRepository diaryRepository;
    private final ReportRepository reportRepository;
    private final ReportQueryPort reportQueryPort;

    /**
     * 提交举报。
     *
     * <p>并发下的重复提交由唯一索引 {@code uk_report_diary_reporter} 兜底：
     * 两个请求同时通过 {@code existsByDiaryAndReporter} 时，后落库的那个会被数据库拒绝。
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportVO file(LoginUser operator, Long diaryId, String reason) {
        Diary diary = diaryRepository.findById(diaryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DIARY_NOT_FOUND));

        if (diary.isOwnedBy(operator.id())) {
            throw new BusinessException(ErrorCode.CANNOT_REPORT_OWN_DIARY);
        }
        if (!diary.isPublicVisible() || diary.getStatus() != DiaryStatus.PUBLISHED) {
            throw new BusinessException(ErrorCode.DIARY_NOT_REPORTABLE,
                    "只能举报已公开的日记，当前状态为「" + diary.getStatus().getLabel() + "」");
        }
        if (reportRepository.existsByDiaryAndReporter(diaryId, operator.id())) {
            throw new BusinessException(ErrorCode.DUPLICATE_REPORT);
        }

        Report saved = reportRepository.save(Report.file(diaryId, operator.id(), reason));
        log.info("提交举报：reportId={}, diaryId={}, reporterId={}",
                saved.getId(), diaryId, operator.id());
        return requireVO(saved.getId());
    }

    /** 我的举报：按提交时间倒序，能看到处理进度与处理说明。 */
    @Transactional(readOnly = true)
    public PageResult<ReportVO> listMine(LoginUser operator, int page, int size, String status) {
        PageResult<ReportListItem> result =
                reportQueryPort.search(ReportSearchQuery.mine(operator.id(), page, size, status));
        return PageResult.of(result.records().stream().map(ReportVO::of).toList(),
                result.total(), result.page(), result.size());
    }

    /** 举报单详情：只能看自己提交的，别人的单子对他来说是"不存在"。 */
    @Transactional(readOnly = true)
    public ReportVO detail(LoginUser operator, Long reportId) {
        ReportListItem item = reportQueryPort.findById(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_NOT_FOUND));
        if (!operator.id().equals(item.reporterId())) {
            throw new BusinessException(ErrorCode.REPORT_NOT_OWNED);
        }
        return ReportVO.of(item);
    }

    private ReportVO requireVO(Long reportId) {
        return reportQueryPort.findById(reportId)
                .map(ReportVO::of)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_NOT_FOUND));
    }
}
