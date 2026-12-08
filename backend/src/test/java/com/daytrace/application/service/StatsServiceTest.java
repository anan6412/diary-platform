package com.daytrace.application.service;

import com.daytrace.application.port.StatsQueryPort;
import com.daytrace.application.query.OpsOverview;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 统计用例测试。
 *
 * <p>业务逻辑只有"区间夹紧"这一条，但它是真实的防护点：
 * 接口层有 {@code @Max(30)}，可服务还可能被定时任务调用，
 * 传 3650 进来就是十次全表分组。三条边界各测一次（0 → 1、31 → 30、正常值原样透传）。
 */
@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    @Mock
    private StatsQueryPort statsQueryPort;

    @InjectMocks
    private StatsService service;

    private static OpsOverview stubOverview() {
        return new OpsOverview(1, 0, 0, 1, 0, 2, 0, 0, 0, 0,
                List.of(new OpsOverview.DailyCount(LocalDate.now(), 1)));
    }

    @Test
    @DisplayName("趋势区间下限：传 0 夹到 1")
    void clampsLowerBound() {
        when(statsQueryPort.overview(anyInt())).thenReturn(stubOverview());

        service.overview(0);

        ArgumentCaptor<Integer> captor = ArgumentCaptor.forClass(Integer.class);
        verify(statsQueryPort).overview(captor.capture());
        assertEquals(1, captor.getValue());
    }

    @Test
    @DisplayName("趋势区间上限：传 31 夹到 30，防止十次全表分组")
    void clampsUpperBound() {
        when(statsQueryPort.overview(anyInt())).thenReturn(stubOverview());

        service.overview(31);

        ArgumentCaptor<Integer> captor = ArgumentCaptor.forClass(Integer.class);
        verify(statsQueryPort).overview(captor.capture());
        assertEquals(30, captor.getValue());
    }

    @Test
    @DisplayName("正常值原样透传，返回值不做二次加工")
    void passesThroughValidValue() {
        when(statsQueryPort.overview(anyInt())).thenReturn(stubOverview());

        OpsOverview overview = service.overview(14);

        assertEquals(1, overview.diaryTotal());
        verify(statsQueryPort).overview(14);
    }
}
