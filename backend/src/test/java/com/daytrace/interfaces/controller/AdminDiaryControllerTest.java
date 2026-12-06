package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.DiaryAuditRecordVO;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.DiaryAuditService;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.advice.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 日记审核接口层测试。
 *
 * <p>重点验证三件事：请求体可以省略（{@code @RequestBody(required = false)} 要真的生效）、
 * 驳回缺理由时由应用层抛的 400 能正确翻成 HTTP 400、以及审核意见确实透传给了服务。
 */
@ExtendWith(MockitoExtension.class)
class AdminDiaryControllerTest {

    private static final Long DIARY_ID = 10L;

    @Mock
    private DiaryAuditService diaryAuditService;

    private MockMvc mockMvc;

    private LoginUser reviewer;

    @BeforeEach
    void setUp() {
        reviewer = new LoginUser(3L, "reviewer", List.of("REVIEWER"),
                List.of("diary:read:all", "diary:audit", "diary:takedown"), "jti", 0L);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminDiaryController(diaryAuditService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(reviewer, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET /pending：返回队列与两个审核动作")
    void pendingReturnsQueue() throws Exception {
        when(diaryAuditService.pendingQueue(anyInt(), anyInt(), any()))
                .thenReturn(PageResult.of(List.of(summaryVo()), 1L, 1L, 10L));

        mockMvc.perform(get("/api/admin/diaries/pending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].status").value("PENDING"));

        verify(diaryAuditService).pendingQueue(1, 10, null);
    }

    @Test
    @DisplayName("POST /{id}/approve：审核意见透传，返回发布后的详情")
    void approvePassesRemark() throws Exception {
        when(diaryAuditService.approve(any(), eq(DIARY_ID), any()))
                .thenReturn(detailVo("PUBLISHED", "已发布"));

        mockMvc.perform(post("/api/admin/diaries/{id}/approve", DIARY_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"内容健康\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        verify(diaryAuditService).approve(reviewer, DIARY_ID, "内容健康");
    }

    @Test
    @DisplayName("POST /{id}/approve 不传请求体：按无意见处理，不报 400")
    void approveWithoutBody() throws Exception {
        when(diaryAuditService.approve(any(), eq(DIARY_ID), isNull()))
                .thenReturn(detailVo("PUBLISHED", "已发布"));

        mockMvc.perform(post("/api/admin/diaries/{id}/approve", DIARY_ID))
                .andExpect(status().isOk());

        verify(diaryAuditService).approve(reviewer, DIARY_ID, null);
    }

    @Test
    @DisplayName("POST /{id}/reject 缺理由：应用层的 400 被翻成 HTTP 400 / 40002")
    void rejectWithoutRemarkMapsTo400() throws Exception {
        when(diaryAuditService.reject(any(), eq(DIARY_ID), any()))
                .thenThrow(new BusinessException(ErrorCode.REJECT_REASON_REQUIRED));

        mockMvc.perform(post("/api/admin/diaries/{id}/reject", DIARY_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40002));
    }

    @Test
    @DisplayName("POST /{id}/takedown：需要 diary:takedown，正常调用时透传说明")
    void takedownPassesRemark() throws Exception {
        when(diaryAuditService.takedown(any(), eq(DIARY_ID), any()))
                .thenReturn(detailVo("TAKEN_DOWN", "已下架"));

        mockMvc.perform(post("/api/admin/diaries/{id}/takedown", DIARY_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"含有违规引流内容\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TAKEN_DOWN"));

        verify(diaryAuditService).takedown(reviewer, DIARY_ID, "含有违规引流内容");
    }

    @Test
    @DisplayName("GET /{id}/audit-records：返回时间线，动作带中文名")
    void auditRecordsReturnsTimeline() throws Exception {
        when(diaryAuditService.records(DIARY_ID)).thenReturn(List.of(
                new DiaryAuditRecordVO(1L, DIARY_ID, "DRAFT", "PENDING", "submit", "提交审核",
                        1L, "USER", null, LocalDateTime.now())));

        mockMvc.perform(get("/api/admin/diaries/{id}/audit-records", DIARY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].action").value("submit"))
                .andExpect(jsonPath("$.data[0].actionLabel").value("提交审核"));
    }

    @Test
    @DisplayName("审核不存在的日记：404 / 40402")
    void missingDiaryMapsTo404() throws Exception {
        when(diaryAuditService.approve(any(), eq(DIARY_ID), any()))
                .thenThrow(new BusinessException(ErrorCode.DIARY_NOT_FOUND));

        mockMvc.perform(post("/api/admin/diaries/{id}/approve", DIARY_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40402));

        verify(diaryAuditService, never()).takedown(any(), any(), any());
    }

    /* ---------------- 构造工具 ---------------- */

    private static DiaryDetailVO detailVo(String status, String label) {
        return new DiaryDetailVO(DIARY_ID, 2L, "冬日窗边", "今天的风很冷", null, null,
                status, label, true, LocalDate.now(), 6, List.of(), List.of(),
                null, LocalDateTime.now(), null);
    }

    private static DiarySummaryVO summaryVo() {
        return new DiarySummaryVO(DIARY_ID, "冬日窗边", "今天的风很冷", null, "PENDING", "待审核",
                true, LocalDate.now(), 6, List.of(), null, LocalDateTime.now(), null);
    }
}
