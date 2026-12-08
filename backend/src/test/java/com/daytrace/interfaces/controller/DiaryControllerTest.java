package com.daytrace.interfaces.controller;

import com.daytrace.application.command.DiaryCreateCommand;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.DiaryApplicationService;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.advice.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 日记接口层测试。
 *
 * <p>用 {@code standaloneSetup} 而不是 {@code @WebMvcTest}：这里要验证的是
 * <b>HTTP 契约</b>——状态码、业务码、字段名、参数校验——不需要拉起安全过滤器链和数据库。
 * 权限注解的语义已在 {@code DaytracePermissionEvaluatorTest} 里单独测过，
 * 这里若再拉 Spring Security，失败原因会混在一起，反而不好定位。
 *
 * <p>登录身份用真实的 {@code LoginUser} 塞进 SecurityContext，而不是 {@code @WithMockUser}：
 * 后者给的是字符串 principal，控制器一调 {@code operator.id()} 就会 NPE，
 * 那样测出来的"通过"是假的。
 */
@ExtendWith(MockitoExtension.class)
class DiaryControllerTest {

    private static final Long DIARY_ID = 10L;

    @Mock
    private DiaryApplicationService diaryApplicationService;

    private MockMvc mockMvc;

    private LoginUser operator;

    @BeforeEach
    void setUp() {
        operator = new LoginUser(1L, "alice", List.of("USER"),
                List.of("diary:create", "diary:read:own", "diary:read:public", "diary:submit", "diary:update:own",
                        "diary:delete:own"), "jti", 0L);
        mockMvc = MockMvcBuilders.standaloneSetup(new DiaryController(diaryApplicationService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(operator, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/diaries：返回 200 与草稿详情，命令里不含作者字段")
    void createReturnsDraft() throws Exception {
        when(diaryApplicationService.create(any(), any())).thenReturn(detailVo("DRAFT", "草稿"));

        mockMvc.perform(post("/api/diaries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"冬日窗边","content":"今天的风很冷","diaryDate":"2026-12-01",
                                 "publicVisible":true,"tagIds":[1,2]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.statusLabel").value("草稿"));

        ArgumentCaptor<DiaryCreateCommand> captor = ArgumentCaptor.forClass(DiaryCreateCommand.class);
        verify(diaryApplicationService).create(eq(operator), captor.capture());
        assertEquals("冬日窗边", captor.getValue().title());
        assertEquals(List.of(1L, 2L), captor.getValue().tagIds());
        assertTrue(captor.getValue().publicWanted());
    }

    @Test
    @DisplayName("POST /api/diaries：标题为空返回 400 与 40000，业务层根本不会被调用")
    void createRejectsBlankTitle() throws Exception {
        String body = mockMvc.perform(post("/api/diaries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"   ","content":"今天的风很冷"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertTrue(body.contains("标题不能为空"), "应把字段级错误原样返回给前端，实际：" + body);
        verify(diaryApplicationService, never()).create(any(), any());
    }

    @Test
    @DisplayName("POST /api/diaries：未来日期被 @PastOrPresent 拦下")
    void createRejectsFutureDate() throws Exception {
        mockMvc.perform(post("/api/diaries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"明天的日记","content":"还没发生","diaryDate":"2099-01-01"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }

    @Test
    @DisplayName("GET /api/diaries/{id}：返回详情与 allowedActions")
    void detailReturnsActions() throws Exception {
        when(diaryApplicationService.detail(any(), eq(DIARY_ID))).thenReturn(detailVo("DRAFT", "草稿"));

        mockMvc.perform(get("/api/diaries/{id}", DIARY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(DIARY_ID))
                .andExpect(jsonPath("$.data.allowedActions[0]").value("SUBMIT"));
    }

    @Test
    @DisplayName("GET /api/diaries/public：分页参数透传，缺省 1/10")
    void publicFeedPassesPaging() throws Exception {
        when(diaryApplicationService.publicFeed(anyInt(), anyInt(), any(), any()))
                .thenReturn(PageResult.of(List.of(summaryVo()), 1L, 2L, 5L));

        mockMvc.perform(get("/api/diaries/public").param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(2));

        verify(diaryApplicationService).publicFeed(2, 5, null, null);
    }

    @Test
    @DisplayName("DELETE /api/diaries/{id}：成功时 data 为 null")
    void deleteReturnsEmptyData() throws Exception {
        mockMvc.perform(delete("/api/diaries/{id}", DIARY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verify(diaryApplicationService).delete(operator, DIARY_ID);
    }

    @Test
    @DisplayName("POST /{id}/submit：状态机拒绝时由全局异常处理器翻成 409 / 40903")
    void submitIllegalTransitionMapsTo409() throws Exception {
        when(diaryApplicationService.submit(any(), eq(DIARY_ID)))
                .thenThrow(new BusinessException(ErrorCode.ILLEGAL_STATE_TRANSITION, "「已发布」的日记不能执行「提交审核」"));

        mockMvc.perform(post("/api/diaries/{id}/submit", DIARY_ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40903));
    }

    @Test
    @DisplayName("其他人访问别人日记：业务异常翻成 403 / 40304")
    void detailNotVisibleMapsTo403() throws Exception {
        when(diaryApplicationService.detail(any(), eq(DIARY_ID)))
                .thenThrow(new BusinessException(ErrorCode.DIARY_NOT_VISIBLE));

        mockMvc.perform(get("/api/diaries/{id}", DIARY_ID))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40304));
    }

    @Test
    @DisplayName("分页参数不是数字：400 而不是 500")
    void nonNumericPageIsBadRequest() throws Exception {
        // 端点本身没坏，是调用方传错了。回 500 会让前端以为服务挂了并触发重试。
        mockMvc.perform(get("/api/diaries").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        verify(diaryApplicationService, never()).listOwn(any(), anyInt(), anyInt(), any(), any(), any());
    }

    /* ---------------- 构造工具 ---------------- */

    private static DiaryDetailVO detailVo(String status, String label) {
        return new DiaryDetailVO(DIARY_ID, 1L, "冬日窗边", "今天的风很冷", null, null,
                status, label, true, LocalDate.now(), 6, List.of(), List.of("SUBMIT"),
                null, LocalDateTime.now(), null);
    }

    private static DiarySummaryVO summaryVo() {
        return new DiarySummaryVO(DIARY_ID, "冬日窗边", "今天的风很冷", null, "PUBLISHED", "已发布",
                true, LocalDate.now(), 6, List.of(), null, LocalDateTime.now(), null);
    }
}
