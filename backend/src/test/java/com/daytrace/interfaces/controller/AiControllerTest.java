package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.AiResultVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.AiApplicationService;
import com.daytrace.interfaces.advice.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AI 接口层测试。
 *
 * <p>standaloneSetup 不加载 Security 过滤链（因此 @PreAuthorize 在这里不生效，
 * 那是安全层的职责、有专门的测试），这里只验证三件事：
 * 路径变量正确传给服务、统一响应体 code=200、真实模型结果原样透给前端。
 */
@ExtendWith(MockitoExtension.class)
class AiControllerTest {

    private static final Long DIARY_ID = 7L;

    @Mock
    private AiApplicationService aiApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AiController(aiApplicationService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        LoginUser user = new LoginUser(1L, "alice", List.of("USER"),
                List.of("ai:summary"), "jti", 0L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/ai/summary/{id}：返回通义千问摘要与模型信息")
    void summaryReturnsResult() throws Exception {
        when(aiApplicationService.summary(any(), eq(DIARY_ID))).thenReturn(
                new AiResultVO("摘要内容", "qwen", "qwen3.7-plus", 12, 18, 240L, List.of()));

        mockMvc.perform(post("/api/ai/summary/{id}", DIARY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.content").value("摘要内容"))
                .andExpect(jsonPath("$.data.provider").value("qwen"))
                .andExpect(jsonPath("$.data.model").value("qwen3.7-plus"));

        verify(aiApplicationService).summary(any(), eq(DIARY_ID));
    }

    @Test
    @DisplayName("POST /api/ai/tags/{id}：推荐标签列表透传")
    void tagsReturnsList() throws Exception {
        when(aiApplicationService.suggestTags(any(), eq(DIARY_ID))).thenReturn(
                new AiResultVO("学习,运动", "qwen", "qwen3.7-plus", 15, 8, 180L,
                        List.of("学习", "运动")));

        mockMvc.perform(post("/api/ai/tags/{id}", DIARY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tags[0]").value("学习"))
                .andExpect(jsonPath("$.data.tags[1]").value("运动"));

        verify(aiApplicationService).suggestTags(any(), eq(DIARY_ID));
    }

    @Test
    @DisplayName("POST /api/ai/mood/{id}：情绪分析结果透传")
    void moodReturnsResult() throws Exception {
        when(aiApplicationService.moodReport(any(), eq(DIARY_ID))).thenReturn(
                new AiResultVO("情绪：积极", "qwen", "qwen3.7-plus", 14, 10, 210L, List.of()));

        mockMvc.perform(post("/api/ai/mood/{id}", DIARY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("情绪：积极"));

        verify(aiApplicationService).moodReport(any(), eq(DIARY_ID));
    }
}
