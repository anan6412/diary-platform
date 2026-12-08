package com.daytrace.infrastructure.persistence.repository;

import com.daytrace.application.port.StatsQueryPort;
import com.daytrace.application.query.OpsOverview;
import com.daytrace.domain.model.AnnouncementStatus;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.ReportStatus;
import com.daytrace.domain.model.UserStatus;
import com.daytrace.infrastructure.persistence.mapper.StatsMapper;
import com.daytrace.infrastructure.persistence.po.DailyCountRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 运营统计查询实现。
 *
 * <p>唯一的"加工"是把趋势日期补全：SQL 的 {@code GROUP BY} 只会返回有数据的日期，
 * 中间空一天就少一个点，前端画折线会把 7 天画成 5 个点、横轴被压缩。
 * 补 0 放在这里而不是前端，是因为"业务上没人写日记的那天记 0"属于数据口径，
 * 不该让每个消费方各自实现一遍。
 */
@Repository
@RequiredArgsConstructor
public class StatsQueryAdapter implements StatsQueryPort {

    private final StatsMapper statsMapper;

    @Override
    public OpsOverview overview(int trendDays) {
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(trendDays - 1L);

        Map<LocalDate, Long> countByDay = new HashMap<>();
        for (DailyCountRow row : statsMapper.countDiaryByDay(start)) {
            if (row.getDay() != null) {
                countByDay.put(row.getDay(), row.getTotal() == null ? 0L : row.getTotal());
            }
        }
        List<OpsOverview.DailyCount> trend = new ArrayList<>(trendDays);
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            trend.add(new OpsOverview.DailyCount(day, countByDay.getOrDefault(day, 0L)));
        }

        return new OpsOverview(
                statsMapper.countDiaries(),
                statsMapper.countDiariesByStatus(DiaryStatus.DRAFT.name()),
                statsMapper.countDiariesByStatus(DiaryStatus.PENDING.name()),
                statsMapper.countDiariesByStatus(DiaryStatus.PUBLISHED.name()),
                statsMapper.countDiariesByStatus(DiaryStatus.REJECTED.name()),
                statsMapper.countUsers(),
                statsMapper.countUsersByStatus(UserStatus.DISABLED.getCode()),
                statsMapper.countReports(),
                statsMapper.countReportsByStatus(ReportStatus.PENDING.name()),
                statsMapper.countAnnouncementsByStatus(AnnouncementStatus.PUBLISHED.name()),
                trend);
    }
}
