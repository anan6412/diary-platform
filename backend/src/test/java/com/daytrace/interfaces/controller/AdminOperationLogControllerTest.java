package com.daytrace.interfaces.controller;

import com.daytrace.application.query.OperationLogItem;
import com.daytrace.application.query.OperationLogQuery;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.OperationLogService;
import com.daytrace.interfaces.advice.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审计日志接口层测试。
 *
 * <p>只验 HTTP 契约：路径、参数绑定、响应结构、时间参数格式。
 * 权限（{@code audit:log:view}）不在这里测 —— {@code standaloneSetup} 不加载安全过滤器链，
 * 断言"没权限返回 403"是断言了一个根本没参与的东西，属于假测试。
 * 权限表达式的语义由 {@code DaytracePermissionEvaluatorTest} 覆盖。
 *
 * <p><b>关于 {@code @Max(100)}</b>：类级 {@code @Validated} 的方法校验依赖 Spring 的方法校验代理，
 * standalone 环境没有它，所以这条路径下 {@code size=200} 不会被拦成 400。
 * 这里断言的是<b>第二道兜底</b>——构造器把 200 收敛到 100。
 * 生产环境两道都在，任何一道失效另一道仍然生效。
 */
@ExtendWith(MockitoExtension.class)
class AdminOperationLogControllerTest {

    @Mock
    private OperationLogService operationLogService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AdminOperationLogController(operationLogService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/admin/operation-logs：默认 page=1 & size=20，返回分页结构")
    void listUsesDefaults() throws Exception {
        when(operationLogService.search(any())).thenReturn(
                PageResult.of(List.of(item("认证", "登录", true)), 1, 1, 20));

        mockMvc.perform(get("/api/admin/operation-logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].module").value("认证"))
                .andExpect(jsonPath("$.data.records[0].action").value("登录"))
                .andExpect(jsonPath("$.data.records[0].success").value(true));

        ArgumentCaptor<OperationLogQuery> captor = ArgumentCaptor.forClass(OperationLogQuery.class);
        verify(operationLogService).search(captor.capture());
        assertEquals(1, captor.getValue().page());
        assertEquals(20, captor.getValue().size());
    }

    @Test
    @DisplayName("筛选参数逐个绑定：模块、操作人、成功与否、关键词、时间范围")
    void listBindsAllFilters() throws Exception {
        when(operationLogService.search(any())).thenReturn(PageResult.empty(1, 20));

        mockMvc.perform(get("/api/admin/operation-logs")
                        .param("page", "2")
                        .param("size", "50")
                        .param("module", "审核")
                        .param("userId", "3")
                        .param("success", "false")
                        .param("keyword", "reject")
                        .param("from", "2026-12-01T00:00:00")
                        .param("to", "2026-12-06T23:59:59"))
                .andExpect(status().isOk());

        OperationLogQuery query = capturedQuery();
        assertEquals(2, query.page());
        assertEquals(50, query.size());
        assertEquals("审核", query.module());
        assertEquals(3L, query.userId());
        assertEquals(Boolean.FALSE, query.success());
        assertEquals("reject", query.keyword());
        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0, 0), query.from());
        assertEquals(LocalDateTime.of(2026, 12, 6, 23, 59, 59), query.to());
    }

    @Test
    @DisplayName("size 超过 100 时由构造器收敛到 100，不会真去查全表")
    void oversizedPageIsCapped() throws Exception {
        when(operationLogService.search(any())).thenReturn(PageResult.empty(1, 100));

        mockMvc.perform(get("/api/admin/operation-logs").param("size", "5000"))
                .andExpect(status().isOk());

        assertEquals(100, capturedQuery().size());
    }

    @Test
    @DisplayName("from 晚于 to 时自动对调，而不是返回 400")
    void reversedRangeIsSwapped() throws Exception {
        when(operationLogService.search(any())).thenReturn(PageResult.empty(1, 20));

        mockMvc.perform(get("/api/admin/operation-logs")
                        .param("from", "2026-12-06T18:00:00")
                        .param("to", "2026-12-01T00:00:00"))
                .andExpect(status().isOk());

        OperationLogQuery query = capturedQuery();
        assertTrue(query.from().isBefore(query.to()));
    }

    @Test
    @DisplayName("GET /api/admin/operation-logs/modules：返回模块名数组")
    void modulesReturnsList() throws Exception {
        when(operationLogService.modules()).thenReturn(List.of("举报", "审核", "认证"));

        mockMvc.perform(get("/api/admin/operation-logs/modules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[1]").value("审核"));
    }

    private OperationLogQuery capturedQuery() {
        ArgumentCaptor<OperationLogQuery> captor = ArgumentCaptor.forClass(OperationLogQuery.class);
        verify(operationLogService).search(captor.capture());
        return captor.getValue();
    }

    private static OperationLogItem item(String module, String action, boolean success) {
        return new OperationLogItem(1L, 3L, "alice", module, action, "POST",
                "/api/auth/login", "127.0.0.1", success, 12, "{\"username\":\"alice\"}",
                LocalDateTime.of(2026, 12, 6, 17, 0));
    }
}
