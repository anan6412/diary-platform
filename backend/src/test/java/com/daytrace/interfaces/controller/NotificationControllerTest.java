package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.NotificationVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.NotificationApplicationService;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通知接口层测试。
 *
 * <p>只测 HTTP 契约：路径、参数名、字段名、状态码与业务码。
 * 权限注解不在这里测 —— {@code standaloneSetup} 不经过安全过滤器链，
 * 在这里断言 403 会得到一个"永远通不过"或"永远通过"的假结论。
 * 真实的 401/403 由 {@code _notification_api_test.py} 打真实端口验证。
 */
@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    private static final LoginUser ALICE =
            new LoginUser(4L, "alice", List.of("USER"), List.of("notification:read"), "jti", 0L);

    @Mock
    private NotificationApplicationService notificationApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new NotificationController(notificationApplicationService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(ALICE, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static NotificationVO vo(long id, boolean read) {
        return new NotificationVO(id, "DIARY_APPROVED", "日记通过", "你的日记已通过审核",
                "审核意见：内容健康", "/diaries/3", "DIARY", 3L, read, LocalDateTime.now());
    }

    @Test
    @DisplayName("GET /api/notifications：返回分页结构，含 typeLabel 与 read")
    void listReturnsPage() throws Exception {
        when(notificationApplicationService.listMine(eq(ALICE), eq(1), eq(10), isNull()))
                .thenReturn(PageResult.of(List.of(vo(11L, false)), 1L, 1, 10));

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(11))
                .andExpect(jsonPath("$.data.records[0].type").value("DIARY_APPROVED"))
                .andExpect(jsonPath("$.data.records[0].typeLabel").value("日记通过"))
                .andExpect(jsonPath("$.data.records[0].read").value(false));
    }

    @Test
    @DisplayName("GET /api/notifications?unreadOnly=true：参数透传到应用层")
    void listPassesUnreadFlag() throws Exception {
        when(notificationApplicationService.listMine(ALICE, 1, 10, true))
                .thenReturn(PageResult.empty(1, 10));

        mockMvc.perform(get("/api/notifications").param("unreadOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        verify(notificationApplicationService).listMine(ALICE, 1, 10, true);
    }

    @Test
    @DisplayName("GET /api/notifications?unreadOnly=false：显式 false 等同不传")
    void listUnreadFalseExplicit() throws Exception {
        when(notificationApplicationService.listMine(ALICE, 1, 10, false))
                .thenReturn(PageResult.empty(1, 10));

        mockMvc.perform(get("/api/notifications").param("unreadOnly", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        verify(notificationApplicationService).listMine(ALICE, 1, 10, false);
    }

    @Test
    @DisplayName("GET /api/notifications/unread-count：返回裸数字，前端直接当角标")
    void unreadCountReturnsNumber() throws Exception {
        when(notificationApplicationService.unreadCount(ALICE)).thenReturn(3L);

        mockMvc.perform(get("/api/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(3));
    }

    @Test
    @DisplayName("PUT /api/notifications/{id}/read：成功返回 200 且 data 为空")
    void markReadOk() throws Exception {
        mockMvc.perform(put("/api/notifications/11/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(nullValue()));

        verify(notificationApplicationService).markRead(ALICE, 11L);
    }

    @Test
    @DisplayName("PUT /api/notifications/{id}/read：别人的通知返回 404 + 40410")
    void markOthersReadReturnsNotFound() throws Exception {
        doThrow(new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND))
                .when(notificationApplicationService).markRead(ALICE, 99L);

        mockMvc.perform(put("/api/notifications/99/read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40410))
                .andExpect(jsonPath("$.message").value("通知不存在"));
    }

    @Test
    @DisplayName("PUT /api/notifications/read-all：返回标记条数")
    void markAllReturnsCount() throws Exception {
        when(notificationApplicationService.markAllRead(ALICE)).thenReturn(5);

        mockMvc.perform(put("/api/notifications/read-all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(5));
    }
}
