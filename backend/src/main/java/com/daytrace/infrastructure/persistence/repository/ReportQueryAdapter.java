package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.application.port.ReportQueryPort;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReportListItem;
import com.daytrace.application.query.ReportSearchQuery;
import com.daytrace.domain.model.ReportStatus;
import com.daytrace.infrastructure.persistence.mapper.DiaryMapper;
import com.daytrace.infrastructure.persistence.mapper.ReportMapper;
import com.daytrace.infrastructure.persistence.mapper.SysUserMapper;
import com.daytrace.infrastructure.persistence.po.DiaryPO;
import com.daytrace.infrastructure.persistence.po.ReportPO;
import com.daytrace.infrastructure.persistence.po.SysUserPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 举报读模型的查询实现。
 *
 * <p>一次列表要拼三张表的信息：举报单本身、被举报日记的标题与状态、举报人/处理人的昵称。
 * 做法是<b>一条分页 SQL + 三次批量补数</b>（日记、用户、待处理数量），
 * 而不是 JOIN 出宽表：
 * <ul>
 *   <li>JOIN 会让"日记被逻辑删除"的行直接消失，举报记录跟着从队列里蒸发，
 *       而这恰恰是需要留档的情况；</li>
 *   <li>JOIN {@code sys_user} 两次（举报人、处理人）会让 SQL 与结果映射都变复杂，
 *       而批量查用户只是一次 {@code IN} 查询。</li>
 * </ul>
 * 无论页大小多少，SQL 条数恒定为 4，不会随页码增长。
 */
@Repository
@RequiredArgsConstructor
public class ReportQueryAdapter implements ReportQueryPort {

    private final ReportMapper reportMapper;
    private final DiaryMapper diaryMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public PageResult<ReportListItem> search(ReportSearchQuery query) {
        QueryWrapper<ReportPO> wrapper = Wrappers.query();
        if (query.reporterId() != null) {
            wrapper.eq("reporter_id", query.reporterId());
        }
        if (query.status() != null) {
            wrapper.eq("status", query.status());
        }
        if (query.isPendingOnly()) {
            // 待处理先来先办，避免积压的老单子永远排在后面
            wrapper.orderByAsc("created_at").orderByAsc("id");
        } else {
            wrapper.orderByDesc("created_at").orderByDesc("id");
        }

        Page<ReportPO> page = reportMapper.selectPage(new Page<>(query.page(), query.size()), wrapper);
        List<ReportListItem> items = enrich(page.getRecords());
        return PageResult.of(items, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public Optional<ReportListItem> findById(Long reportId) {
        if (reportId == null) {
            return Optional.empty();
        }
        ReportPO po = reportMapper.selectById(reportId);
        if (po == null) {
            return Optional.empty();
        }
        return enrich(List.of(po)).stream().findFirst();
    }

    /* ---------------- 批量补数 ---------------- */

    private List<ReportListItem> enrich(List<ReportPO> reports) {
        if (reports.isEmpty()) {
            return List.of();
        }
        Set<Long> diaryIds = reports.stream().map(ReportPO::getDiaryId).collect(Collectors.toSet());

        Map<Long, DiaryPO> diaries = byId(
                diaryIds.isEmpty() ? List.of() : diaryMapper.selectBatchIds(diaryIds),
                DiaryPO::getId);

        Set<Long> userIds = reports.stream()
                .flatMap(r -> java.util.stream.Stream.of(r.getReporterId(), r.getHandledBy()))
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, SysUserPO> users = byId(
                userIds.isEmpty() ? List.of() : sysUserMapper.selectBatchIds(userIds),
                SysUserPO::getId);

        Map<Long, Long> pendingByDiary = pendingCounts(diaryIds);

        return reports.stream()
                .map(po -> {
                    DiaryPO diary = diaries.get(po.getDiaryId());
                    ReportStatus status = ReportStatus.of(po.getStatus());
                    return new ReportListItem(
                            po.getId(),
                            po.getDiaryId(),
                            diary == null ? null : diary.getTitle(),
                            diary == null ? null : diary.getStatus(),
                            diary == null ? null : diary.getAuthorId(),
                            po.getReporterId(),
                            displayName(users.get(po.getReporterId())),
                            po.getReason(),
                            status.name(),
                            status.getLabel(),
                            po.getHandledBy(),
                            displayName(users.get(po.getHandledBy())),
                            po.getHandleRemark(),
                            po.getHandledAt(),
                            po.getCreatedAt(),
                            pendingByDiary.getOrDefault(po.getDiaryId(), 0L));
                })
                .toList();
    }

    /**
     * 当前页涉及日记的"待处理举报数"，一条 {@code GROUP BY} 查完。
     *
     * <p>逐条 {@code count} 会变成 N+1；在 SQL 里算好，前端直接能显示"这篇被 3 人举报"。
     */
    private Map<Long, Long> pendingCounts(Collection<Long> diaryIds) {
        if (diaryIds.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = reportMapper.selectMaps(Wrappers.<ReportPO>query()
                .select("diary_id", "COUNT(1) AS pending_count")
                .in("diary_id", diaryIds)
                .eq("status", ReportStatus.PENDING.name())
                .groupBy("diary_id"));

        Map<Long, Long> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Long diaryId = asLong(row.get("diary_id"));
            Long count = asLong(row.get("pending_count"));
            if (diaryId != null && count != null) {
                result.put(diaryId, count);
            }
        }
        return result;
    }

    private static <T> Map<Long, T> byId(List<T> rows, Function<T, Long> idOf) {
        return rows.stream().collect(Collectors.toMap(idOf, Function.identity(), (a, b) -> a));
    }

    /**
     * 昵称优先，没填昵称退回登录名。
     *
     * <p>处理人为空说明还没人处理，这里返回 {@code null} 而不是"系统"，
     * 前端据此显示"待处理"，语义不会被一个假名字污染。
     */
    private static String displayName(SysUserPO user) {
        if (user == null) {
            return null;
        }
        return user.getNickname() == null || user.getNickname().isBlank()
                ? user.getUsername()
                : user.getNickname();
    }

    private static Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return value == null ? null : Long.valueOf(value.toString());
    }
}
