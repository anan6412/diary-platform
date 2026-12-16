package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.ReactionResultVO;
import com.daytrace.application.dto.ReactionStatsVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.ReactionApplicationService;
import com.daytrace.interfaces.advice.GlobalExceptionHandler;
import com.daytrace.interfaces.dto.ReactionRequest;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 互动接口层测试。
 *
 * <p>standaloneSetup 不加载 Security 过滤链（@PreAuthorize 在安全层测试中覆盖），
 * 这里只验证：请求体正确映射到服务、统一响应体、结果原样透给前端，
 * 以及 @Valid 对空 diaryId 的拦截。
 */
@ExtendWith(MockitoExtension.class)
class ReactionControllerTest {

    private static final Long DIARY_ID = 10L;

    @Mock
    private ReactionApplicationService reactionApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ReactionController(reactionApplicationService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        LoginUser user = new LoginUser(2L, "bob", List.of("USER"),
                List.of("reaction:create", "reaction:read:own"), "jti", 0L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/reactions：点赞成功返回 active 与统计")
    void toggleLike() throws Exception {
        when(reactionApplicationService.toggle(any(), eq(DIARY_ID), eq("LIKE")))
                .thenReturn(new ReactionResultVO(DIARY_ID, "LIKE", true,
                        new ReactionStatsVO(1, 0, true, false)));

        mockMvc.perform(post("/api/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"diaryId\":10,\"type\":\"LIKE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.diaryId").value(10))
                .andExpect(jsonPath("$.data.type").value("LIKE"))
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.stats.likeCount").value(1));

        verify(reactionApplicationService).toggle(any(), eq(DIARY_ID), eq("LIKE"));
    }

    @Test
    @DisplayName("POST /api/reactions：diaryId 为空被 @Valid 拦截")
    void toggleRejectsMissingDiaryId() throws Exception {
        mockMvc.perform(post("/api/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"LIKE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/reactions/stats/{id}：统计透传")
    void stats() throws Exception {
        when(reactionApplicationService.statsOfDiary(any(), eq(DIARY_ID)))
                .thenReturn(new ReactionStatsVO(5, 3, true, false));

        mockMvc.perform(get("/api/reactions/stats/{id}", DIARY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.likeCount").value(5))
                .andExpect(jsonPath("$.data.favoriteCount").value(3))
                .andExpect(jsonPath("$.data.liked").value(true))
                .andExpect(jsonPath("$.data.favorited").value(false));
    }

    @Test
    @DisplayName("GET /api/reactions/mine：按类型与分页参数透传")
    void listMine() throws Exception {
        mockMvc.perform(get("/api/reactions/mine")
                        .param("type", "FAVORITE")
                        .param("page", "2")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(reactionApplicationService).listMine(any(), eq("FAVORITE"), eq(2), eq(10));
    }
}
