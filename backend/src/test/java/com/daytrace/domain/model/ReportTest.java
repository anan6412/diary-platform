package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 举报聚合规则测试。
 *
 * <p>重点不在"能不能存进去"，而在四条约束：理由必填、处理说明必填、
 * 处理是终态、处理人不能为空。这四条里任何一条失守，
 * 举报流程就退化成"点一下按钮"的摆设。
 */
class ReportTest {

    private static final Long DIARY_ID = 10L;
    private static final Long REPORTER_ID = 2L;
    private static final Long HANDLER_ID = 3L;

    @Test
    @DisplayName("提交举报：默认待处理，处理相关字段全为空")
    void fileCreatesPendingReport() {
        Report report = Report.file(DIARY_ID, REPORTER_ID, "  这篇大段抄袭站外文章  ");

        assertEquals(ReportStatus.PENDING, report.getStatus());
        assertEquals("这篇大段抄袭站外文章", report.getReason(), "理由两端空白应被去掉");
        assertFalse(report.isHandled());
        assertEquals(null, report.getHandledBy());
        assertEquals(null, report.getHandledAt());
    }

    @Test
    @DisplayName("提交举报：理由为空白时拒绝")
    void fileRejectsBlankReason() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> Report.file(DIARY_ID, REPORTER_ID, "   "));
        assertEquals(ErrorCode.REPORT_REASON_REQUIRED, e.getErrorCode());
    }

    @Test
    @DisplayName("提交举报：理由只有 1 个字时拒绝")
    void fileRejectsTooShortReason() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> Report.file(DIARY_ID, REPORTER_ID, "差"));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
    }

    @Test
    @DisplayName("提交举报：理由超过 200 字时拒绝")
    void fileRejectsTooLongReason() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> Report.file(DIARY_ID, REPORTER_ID, "抄".repeat(201)));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
    }

    @Test
    @DisplayName("提交举报：目标与举报人都不能为空")
    void fileRequiresIds() {
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class,
                        () -> Report.file(null, REPORTER_ID, "抄袭他人内容")).getErrorCode());
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class,
                        () -> Report.file(DIARY_ID, null, "抄袭他人内容")).getErrorCode());
    }

    @Test
    @DisplayName("判定成立：状态、处理人、说明、处理时间都被写入")
    void acceptFillsHandlerFields() {
        Report handled = Report.file(DIARY_ID, REPORTER_ID, "抄袭他人内容")
                .accept(HANDLER_ID, "  经比对确属抄袭  ");

        assertEquals(ReportStatus.ACCEPTED, handled.getStatus());
        assertEquals(HANDLER_ID, handled.getHandledBy());
        assertEquals("经比对确属抄袭", handled.getHandleRemark());
        assertNotNull(handled.getHandledAt());
        assertTrue(handled.isHandled());
        assertEquals("已成立", handled.getStatus().getLabel());
    }

    @Test
    @DisplayName("判定驳回：不影响举报人、理由等原始字段")
    void rejectKeepsOriginalFields() {
        Report filed = Report.file(DIARY_ID, REPORTER_ID, "内容引起不适");
        Report handled = filed.reject(HANDLER_ID, "未达到违规标准");

        assertEquals(ReportStatus.REJECTED, handled.getStatus());
        assertEquals(REPORTER_ID, handled.getReporterId());
        assertEquals("内容引起不适", handled.getReason());
    }

    @Test
    @DisplayName("处理是终态：已成立的不能再驳回")
    void cannotHandleTwice() {
        Report accepted = Report.file(DIARY_ID, REPORTER_ID, "抄袭他人内容")
                .accept(HANDLER_ID, "成立");

        BusinessException e = assertThrows(BusinessException.class,
                () -> accepted.reject(HANDLER_ID, "改判不成立"));
        assertEquals(ErrorCode.REPORT_ALREADY_HANDLED, e.getErrorCode());
    }

    @Test
    @DisplayName("处理说明必填")
    void acceptRequiresRemark() {
        Report report = Report.file(DIARY_ID, REPORTER_ID, "抄袭他人内容");
        assertEquals(ErrorCode.REPORT_REMARK_REQUIRED,
                assertThrows(BusinessException.class, () -> report.accept(HANDLER_ID, "  "))
                        .getErrorCode());
        assertEquals(ErrorCode.REPORT_REMARK_REQUIRED,
                assertThrows(BusinessException.class, () -> report.reject(HANDLER_ID, null))
                        .getErrorCode());
    }

    @Test
    @DisplayName("处理人不能为空")
    void acceptRequiresHandler() {
        Report report = Report.file(DIARY_ID, REPORTER_ID, "抄袭他人内容");
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class, () -> report.accept(null, "成立"))
                        .getErrorCode());
    }

    @Test
    @DisplayName("处理说明超过 500 字时拒绝")
    void acceptRejectsTooLongRemark() {
        Report report = Report.file(DIARY_ID, REPORTER_ID, "抄袭他人内容");
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class,
                        () -> report.accept(HANDLER_ID, "查".repeat(501))).getErrorCode());
    }

    @Test
    @DisplayName("仓储还原：状态为空时按待处理处理")
    void restoreDefaultsToPending() {
        Report restored = Report.restore(1L, DIARY_ID, REPORTER_ID, "抄袭",
                null, null, null, null, null, null);
        assertEquals(ReportStatus.PENDING, restored.getStatus());
    }

    @Test
    @DisplayName("归属判断：只有提交人自己算自己的举报")
    void isFiledBy() {
        Report report = Report.file(DIARY_ID, REPORTER_ID, "抄袭他人内容");
        assertTrue(report.isFiledBy(REPORTER_ID));
        assertFalse(report.isFiledBy(HANDLER_ID));
        assertFalse(report.isFiledBy(null));
    }

    @Test
    @DisplayName("状态解析：大小写不敏感，未知状态报参数错误")
    void statusOf() {
        assertEquals(ReportStatus.PENDING, ReportStatus.of("pending"));
        assertEquals(ReportStatus.ACCEPTED, ReportStatus.of("ACCEPTED"));
        assertEquals(ReportStatus.PENDING, ReportStatus.of(null));
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class, () -> ReportStatus.of("CLOSED")).getErrorCode());
    }
}
