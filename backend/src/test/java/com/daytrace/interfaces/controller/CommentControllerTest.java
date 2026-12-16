package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.CommentVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.CommentApplicationService;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 评论接口层测试。
 *
 * <p>standaloneSetup 不加载 Security 过滤链（@PreAuthorize 不在这里生效，那是安全层的事），
 * 这里验证：路径/参数正确传给服务、请求体反序列化、统一响应体 code=200。
 */
@ExtendWith(MockitoExtension.class)
class CommentControllerTest {

    private static final Long DIARY_ID = 7L;
    private static final Long COMMENT_ID = 11L;

    @Mock
    private CommentApplicationService commentApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CommentController(commentApplicationService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        LoginUser user = new LoginUser(1L, "alice", List.of("USER"),
                List.of("comment:create", "comment:delete:own"), "jti", 0L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/comments：请求体正确传给服务并返回视图")
    void createReturnsVo() throws Exception {
        when(commentApplicationService.create(any(), eq(DIARY_ID), eq("写得真好")))
                .thenReturn(vo("写得真好"));

        mockMvc.perform(post("/api/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"diaryId\":7,\"content\":\"写得真好\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(COMMENT_ID))
                .andExpect(jsonPath("$.data.content").value("写得真好"));

        verify(commentApplicationService).create(any(), eq(DIARY_ID), eq("写得真好"));
    }

    @Test
    @DisplayName("POST /api/comments：空内容被 Bean Validation 拒绝")
    void createBlankContentRejected() throws Exception {
        mockMvc.perform(post("/api/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"diaryId\":7,\"content\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/comments?diaryId=：分页参数传给服务")
    void listByDiary() throws Exception {
        when(commentApplicationService.listByDiary(any(), eq(DIARY_ID), eq(1), eq(20)))
                .thenReturn(com.daytrace.application.query.PageResult.of(
                        List.of(vo("内容")), 1, 1, 20));

        mockMvc.perform(get("/api/comments")
                        .param("diaryId", String.valueOf(DIARY_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].content").value("内容"));

        verify(commentApplicationService).listByDiary(any(), eq(DIARY_ID), eq(1), eq(20));
    }

    @Test
    @DisplayName("DELETE /api/comments/{id}：调用删除并返回成功")
    void deleteCallsService() throws Exception {
        mockMvc.perform(delete("/api/comments/{id}", COMMENT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(commentApplicationService).delete(any(), eq(COMMENT_ID));
    }

    private static CommentVO vo(String content) {
        return new CommentVO(COMMENT_ID, DIARY_ID, 1L, "alice", content,
                "VISIBLE", "可见", true);
    }
}
