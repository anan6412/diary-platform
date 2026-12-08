package com.daytrace.application.service;

import com.daytrace.application.port.StatsQueryPort;
import com.daytrace.application.query.OpsOverview;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 运营统计用例。
 *
 * <p>薄得只剩参数收敛：把趋势区间夹到 1~30 天。这一步必须在服务里做，
 * 不能只靠接口层的 {@code @Min/@Max} —— 服务也可能被定时任务、导出脚本调用，
 * 传个 3650 天进来就是十次全表分组。
 *
 * <p>权限不在这一层：{@code @PreAuthorize} 的 {@code stats:view} 由 Controller 拦，
 * 与其它模块一致。
 */
@Service
@RequiredArgsConstructor
public class StatsService {

    /** 趋势区间上限。看板最多看一个月，再长应该导出而不是画在卡片里。 */
    private static final int MAX_TREND_DAYS = 30;

    private final StatsQueryPort statsQueryPort;

    @Transactional(readOnly = true)
    public OpsOverview overview(int trendDays) {
        int days = Math.max(1, Math.min(trendDays, MAX_TREND_DAYS));
        return statsQueryPort.overview(days);
    }
}
