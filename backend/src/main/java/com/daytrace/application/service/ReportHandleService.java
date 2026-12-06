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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 举报处理用例（审核员 / 管理员视角）。
 *
 * <p>处理的落点有两件事：<b>给举报单下结论</b>，以及<b>决定要不要动那篇日记</b>。
 * 后者不是自动的 —— "举报成立"不等于"内容一定违规"，也可能只是争议措辞；
 * 所以是否联动下架由处理人在请求里显式指定，而不是由状态自动推导。
 *
 * <p>三条约束：
 * <ol>
 *   <li>不能处理自己提交的举报 —— 自举报自处理，等于没有审核；</li>
 *   <li>要联动下架，必须另有 {@code diary:takedown} 权限：会判违规 ≠ 有权下架，
 *       运营角色有前者的场景很常见，但不能顺手删内容；</li>
 *   <li>日记已不在"已发布"状态时只下结论、不再下架 —— 作者自己收回或已删的内容，
 *       强行流转会抛状态机异常，把整笔处理回滚掉，反而让举报永远处理不了。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportHandleService {

    private static final String PERM_TAKEDOWN = "diary:takedown";

    private final ReportRepository reportRepository;
    private final ReportQueryPort reportQueryPort;
    private final DiaryRepository diaryRepository;
    private final DiaryAuditService diaryAuditService;
    private final ApplicationEventPublisher eventPublisher;

    /** 举报队列：默认只查待处理，先举报先处理。 */
    @Transactional(readOnly = true)
    public PageResult<ReportVO> queue(int page, int size, String status) {
        PageResult<ReportListItem> result =
                reportQueryPort.search(ReportSearchQuery.queue(page, size, status));
        return PageResult.of(result.records().stream().map(ReportVO::of).toList(),
                result.total(), result.page(), result.size());
    }

    @Transactional(readOnly = true)
    public ReportVO detail(Long reportId) {
        return requireVO(reportId);
    }

    /**
     * 判定举报成立。
     *
     * @param takedown 是否同时强制下架被举报日记；为 true 时要求操作人有 {@code diary:takedown}
     */
    @Transactional(rollbackFor = Exception.class)
    public ReportVO accept(LoginUser operator, Long reportId, String remark, boolean takedown) {
        Report report = requireReport(reportId);
        assertNotOwnReport(operator, report);
        if (takedown && !operator.hasPermission(PERM_TAKEDOWN)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "没有下架内容的权限，无法联动下架");
        }

        Report handled = report.accept(operator.id(), remark);
        reportRepository.save(handled);

        boolean tookDown = takedown && takeDownIfPublished(operator, report.getDiaryId(), remark);
        publish(handled, tookDown);
        log.info("举报成立：reportId={}, diaryId={}, handlerId={}, tookDown={}",
                reportId, report.getDiaryId(), operator.id(), tookDown);
        return requireVO(reportId);
    }

    /** 判定举报不成立。不成立不需要写理由之外的动作，也不必碰日记。 */
    @Transactional(rollbackFor = Exception.class)
    public ReportVO reject(LoginUser operator, Long reportId, String remark) {
        Report report = requireReport(reportId);
        assertNotOwnReport(operator, report);

        Report handled = report.reject(operator.id(), remark);
        reportRepository.save(handled);

        publish(handled, false);
        log.info("举报驳回：reportId={}, diaryId={}, handlerId={}",
                reportId, report.getDiaryId(), operator.id());
        return requireVO(reportId);
    }

    /* ---------------- 内部 ---------------- */

    /**
     * 只有"已发布"的日记可以被下架。
     *
     * <p>返回 false 不算失败：举报结论仍然成立，只是内容已经不在公开流里了
     * （作者转私密、已被别的举报下架、已删除）。把这种情况当异常抛出去，
     * 会让举报单永远停在待处理。
     */
    private boolean takeDownIfPublished(LoginUser operator, Long diaryId, String remark) {
        Diary diary = diaryRepository.findById(diaryId).orElse(null);
        if (diary == null) {
            log.info("举报联动下架跳过：日记已删除，diaryId={}", diaryId);
            return false;
        }
        if (diary.getStatus() != DiaryStatus.PUBLISHED) {
            log.info("举报联动下架跳过：日记当前状态为 {}，diaryId={}", diary.getStatus(), diaryId);
            return false;
        }
        diaryAuditService.takedown(operator, diaryId, "举报成立：" + remark);
        return true;
    }

    private void publish(Report handled, boolean tookDown) {
        eventPublisher.publishEvent(new ReportHandledEvent(
                handled.getId(), handled.getDiaryId(), handled.getReporterId(),
                handled.getStatus().name(), handled.getHandledBy(), handled.getHandleRemark(), tookDown));
    }

    private void assertNotOwnReport(LoginUser operator, Report report) {
        if (report.isFiledBy(operator.id())) {
            throw new BusinessException(ErrorCode.CANNOT_HANDLE_OWN_REPORT);
        }
    }

    private Report requireReport(Long reportId) {
        return reportRepository.findById(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_NOT_FOUND));
    }

    private ReportVO requireVO(Long reportId) {
        return reportQueryPort.findById(reportId)
                .map(ReportVO::of)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_NOT_FOUND));
    }
}
