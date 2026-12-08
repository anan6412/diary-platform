package com.daytrace.application.query;

import java.time.LocalDate;
import java.util.List;

/**
 * 运营概览（读模型）。
 *
 * <p>刻意用"一组扁平计数 + 一条趋势"，而不是返回原始实体列表：
 * 看板只关心数字，返回实体等于把整张表的字段泄露给一个只需要计数的地方，
 * 也让前端被迫在浏览器里做聚合。
 *
 * <p>计数分两类：
 * <ul>
 *   <li><b>存量</b>（总数、待审、已发布）—— 反映当前积压，审核员的班次安排看这个；</li>
 *   <li><b>趋势</b>（近 N 天每日新增）—— 反映增长速度，运营判断活动效果看这个。</li>
 * </ul>
 *
 * <p>趋势里缺失的日期由适配器补 0，前端拿到的一定是连续日期，
 * 不用再为"这天没人写日记所以没有这一行"写额外的补点逻辑。
 */
public record OpsOverview(
        long diaryTotal,
        long diaryDraft,
        long diaryPending,
        long diaryPublished,
        long diaryRejected,
        long userTotal,
        long userDisabled,
        long reportTotal,
        long reportPending,
        long announcementPublished,
        List<DailyCount> diaryTrend
) {

    /**
     * 某一天的新增日记数。
     *
     * @param date  日期（服务器时区）
     * @param count 当天新建的日记篇数
     */
    public record DailyCount(LocalDate date, long count) {
    }
}
