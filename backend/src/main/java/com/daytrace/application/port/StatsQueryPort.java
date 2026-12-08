package com.daytrace.application.port;

import com.daytrace.application.query.OpsOverview;

/**
 * 运营统计查询端口。
 *
 * <p>统计是典型的"读模型"，不需要聚合根：它不修改任何状态，也不该被领域规则约束
 * （比如"草稿不能直接发布"跟"统计里有几篇草稿"没有关系）。所以这里只声明一个能力，
 * SQL 写在基础设施层，应用层看不到任何表名。
 *
 * <p>为什么单独一个端口而不是塞进 {@code DiaryQueryPort}：看板要跨 diary / sys_user /
 * report / announcement 四张表，任何一个领域仓储都不该承担跨聚合的计数。
 */
public interface StatsQueryPort {

    /**
     * 取运营概览。
     *
     * @param trendDays 趋势区间的天数（含今天），调用方负责把它限制在合理范围内
     */
    OpsOverview overview(int trendDays);
}
