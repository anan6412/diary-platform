package com.daytrace.application.service;

import com.daytrace.application.port.OperationLogQueryPort;
import com.daytrace.application.query.OperationLogItem;
import com.daytrace.application.query.OperationLogQuery;
import com.daytrace.application.query.PageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审计日志查询服务与查询条件测试。
 *
 * <p>服务层只是转发，但<b>参数规范化不是转发</b>：审计表只增不删，
 * 一个没卡住上限的 {@code size} 就能让管理端页面把整张表拉进内存。
 * 下面一半的用例都在守这个边界。
 */
@ExtendWith(MockitoExtension.class)
class OperationLogServiceTest {

    @Mock
    private OperationLogQueryPort operationLogQueryPort;

    @InjectMocks
    private OperationLogService operationLogService;

    @Test
    @DisplayName("分页参数越界被收敛：page<1 归 1，size<=0 取默认 20")
    void normalizesPagination() {
        OperationLogQuery query = new OperationLogQuery(0, 0, null, null, null, null, null, null);

        assertEquals(1, query.page());
        assertEquals(20, query.size());
    }

    @Test
    @DisplayName("size 上限 100：传 9999 也只查 100 条")
    void capsPageSize() {
        assertEquals(100, new OperationLogQuery(1, 9999, null, null, null, null, null, null).size());
        assertEquals(5, new OperationLogQuery(1, 5, null, null, null, null, null, null).size());
    }

    @Test
    @DisplayName("时间范围传反自动对调，不返回 400 折腾用户")
    void swapsReversedTimeRange() {
        LocalDateTime later = LocalDateTime.of(2026, 12, 6, 18, 0);
        LocalDateTime earlier = LocalDateTime.of(2026, 12, 1, 0, 0);

        OperationLogQuery query = new OperationLogQuery(1, 20, null, null, null, null, later, earlier);

        assertEquals(earlier, query.from());
        assertEquals(later, query.to());
    }

    @Test
    @DisplayName("空白字符串归一为 null，避免 where module = '' 这种查不到任何东西的条件")
    void blanksBecomeNull() {
        OperationLogQuery query = new OperationLogQuery(1, 20, "   ", null, null, "  ", null, null);

        assertNull(query.module());
        assertNull(query.keyword());
    }

    @Test
    @DisplayName("查询条件原样交给端口，服务层不偷偷改筛选语义")
    void searchDelegatesToPort() {
        OperationLogQuery query = new OperationLogQuery(2, 50, "审核", 3L, false, "reject", null, null);
        PageResult<OperationLogItem> expected = PageResult.of(List.of(), 0, 2, 50);
        when(operationLogQueryPort.search(query)).thenReturn(expected);

        PageResult<OperationLogItem> actual = operationLogService.search(query);

        assertEquals(expected, actual);
        ArgumentCaptor<OperationLogQuery> captor = ArgumentCaptor.forClass(OperationLogQuery.class);
        verify(operationLogQueryPort).search(captor.capture());
        assertEquals("审核", captor.getValue().module());
        assertEquals(3L, captor.getValue().userId());
        assertEquals(Boolean.FALSE, captor.getValue().success());
    }

    @Test
    @DisplayName("模块下拉：直接返回端口给的去重结果")
    void modulesDelegatesToPort() {
        when(operationLogQueryPort.distinctModules()).thenReturn(List.of("举报", "审核", "认证"));

        List<String> modules = operationLogService.modules();

        assertEquals(3, modules.size());
        assertTrue(modules.contains("审核"));
    }
}
