package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 举报单聚合根。
 *
 * <p>它守护的规则只有四条，但每一条都对应一次真实事故：
 * <ol>
 *   <li><b>谁不能举报</b>：不能举报自己的日记 —— 否则作者可以自己举报自己，
 *       制造一条"被举报"的假记录，用来申诉或甩锅；</li>
 *   <li><b>什么能举报</b>：只能举报<b>已发布且公开</b>的日记。私密内容别人本来就看不到，
 *       举报它意味着举报人已经通过非正常渠道拿到内容，这属于另一个问题；</li>
 *   <li><b>不能重复举报</b>：同一人对同一篇只能有一条，靠唯一索引兜底（并发下也拦得住）；</li>
 *   <li><b>处理是终态</b>：成立或驳回之后不能再改，平台结论不能反复横跳。</li>
 * </ol>
 *
 * <p>「有没有 {@code report:create} 权限」不在这里判断 —— 那是安全层的事。
 * 这里只回答「就算你能举报，这一次举报成立吗」。
 */
@Getter
public class Report {

    /** 与 {@code report.reason} 列宽一致。 */
    private static final int MAX_REASON_LENGTH = 200;

    /** 与 {@code report.handle_remark} 列宽一致。 */
    private static final int MAX_REMARK_LENGTH = 500;

    /** 太短的举报理由没有信息量（"违规""不好"），但也不该严到让人编不出话。 */
    private static final int MIN_REASON_LENGTH = 2;

    private final Long id;
    private final Long diaryId;
    private final Long reporterId;
    private final String reason;
    private final ReportStatus status;
    private final Long handledBy;
    private final String handleRemark;
    private final LocalDateTime handledAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    private Report(Long id, Long diaryId, Long reporterId, String reason, ReportStatus status,
                   Long handledBy, String handleRemark, LocalDateTime handledAt,
                   LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.diaryId = diaryId;
        this.reporterId = reporterId;
        this.reason = reason;
        this.status = status;
        this.handledBy = handledBy;
        this.handleRemark = handleRemark;
        this.handledAt = handledAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** 仓储还原，不做校验：库里已有的数据就是既成事实。 */
    public static Report restore(Long id, Long diaryId, Long reporterId, String reason,
                                 ReportStatus status, Long handledBy, String handleRemark,
                                 LocalDateTime handledAt, LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new Report(id, diaryId, reporterId, reason,
                status == null ? ReportStatus.PENDING : status,
                handledBy, handleRemark, handledAt, createdAt, updatedAt);
    }

    /**
     * 提交举报。
     *
     * <p>状态一律从 {@link ReportStatus#PENDING} 开始：没有"提交即已处理"这种入口。
     */
    public static Report file(Long diaryId, Long reporterId, String reason) {
        if (diaryId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "举报目标不能为空");
        }
        if (reporterId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "举报人不能为空");
        }
        return new Report(null, diaryId, reporterId, requireReason(reason),
                ReportStatus.PENDING, null, null, null, null, null);
    }

    /* ---------------- 查询 ---------------- */

    public boolean isFiledBy(Long userId) {
        return userId != null && Objects.equals(reporterId, userId);
    }

    public boolean isHandled() {
        return status.isHandled();
    }

    /* ---------------- 处理 ---------------- */

    /**
     * 判定成立。
     *
     * @param remark 处理说明，必填 —— 成立意味着对被举报人作出了不利认定，
     *               没有说明等于"不告诉你为什么"，申诉时无据可查
     */
    public Report accept(Long handlerId, String remark) {
        return handle(ReportStatus.ACCEPTED, handlerId, remark);
    }

    /** 判定驳回。 */
    public Report reject(Long handlerId, String remark) {
        return handle(ReportStatus.REJECTED, handlerId, remark);
    }

    /** 处理前统一校验：已处理过的不允许再处理，保证结论只有一个。 */
    public void assertPending() {
        if (isHandled()) {
            throw new BusinessException(ErrorCode.REPORT_ALREADY_HANDLED,
                    "该举报已「" + status.getLabel() + "」，不能重复处理");
        }
    }

    private Report handle(ReportStatus target, Long handlerId, String remark) {
        assertPending();
        if (handlerId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "处理人不能为空");
        }
        return new Report(id, diaryId, reporterId, reason, target,
                handlerId, requireRemark(remark), LocalDateTime.now(), createdAt, updatedAt);
    }

    /* ---------------- 校验 ---------------- */

    private static String requireReason(String reason) {
        String value = reason == null ? "" : reason.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.REPORT_REASON_REQUIRED);
        }
        int length = value.codePointCount(0, value.length());
        if (length < MIN_REASON_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "举报理由至少 " + MIN_REASON_LENGTH + " 个字");
        }
        if (length > MAX_REASON_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "举报理由最多 " + MAX_REASON_LENGTH + " 个字");
        }
        return value;
    }

    private static String requireRemark(String remark) {
        String value = remark == null ? "" : remark.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.REPORT_REMARK_REQUIRED);
        }
        if (value.codePointCount(0, value.length()) > MAX_REMARK_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "处理说明最多 " + MAX_REMARK_LENGTH + " 个字");
        }
        return value;
    }
}
