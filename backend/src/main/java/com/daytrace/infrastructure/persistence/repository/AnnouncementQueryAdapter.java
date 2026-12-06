package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.application.port.AnnouncementQueryPort;
import com.daytrace.application.query.AnnouncementListItem;
import com.daytrace.application.query.AnnouncementSearchQuery;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.model.AnnouncementStatus;
import com.daytrace.infrastructure.persistence.mapper.AnnouncementMapper;
import com.daytrace.infrastructure.persistence.mapper.SysUserMapper;
import com.daytrace.infrastructure.persistence.po.AnnouncementPO;
import com.daytrace.infrastructure.persistence.po.SysUserPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 公告读模型的查询实现。
 *
 * <p>一条分页 SQL 加一次批量补用户昵称，SQL 条数恒定为 2，不随页大小增长
 * （与 {@code ReportQueryAdapter} 同一原则）。
 *
 * <p><b>排序为什么要"置顶优先"</b>：前台列表按 {@code pinned DESC, created_at DESC, id DESC}
 * 排，置顶公告永远在上面，同组内最新的在前。
 * 建表时的 {@code idx_ann_status_pinned (status, pinned, created_at)} 正是为这条查询准备的，
 * 状态与置顶都是等值过滤，排序字段紧随其后，不需要额外 filesort。
 */
@Repository
@RequiredArgsConstructor
public class AnnouncementQueryAdapter implements AnnouncementQueryPort {

    private final AnnouncementMapper announcementMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public PageResult<AnnouncementListItem> search(AnnouncementSearchQuery query) {
        QueryWrapper<AnnouncementPO> wrapper = Wrappers.query();
        if (query.status() != null) {
            wrapper.eq("status", query.status().getValue());
        }
        if (query.pinnedOnly()) {
            wrapper.eq("pinned", 1);
        }
        if (query.keyword() != null) {
            wrapper.like("title", query.keyword());
        }
        wrapper.orderByDesc("pinned").orderByDesc("created_at").orderByDesc("id");

        Page<AnnouncementPO> page =
                announcementMapper.selectPage(new Page<>(query.page(), query.size()), wrapper);
        return PageResult.of(enrich(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public Optional<AnnouncementListItem> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        AnnouncementPO po = announcementMapper.selectById(id);
        if (po == null) {
            return Optional.empty();
        }
        return enrich(List.of(po)).stream().findFirst();
    }

    /** 把发布人 ID 换成昵称；查不到用户（理论上不会）时退回 null，由前端显示"未知发布人"。 */
    private List<AnnouncementListItem> enrich(List<AnnouncementPO> announcements) {
        if (announcements.isEmpty()) {
            return List.of();
        }
        Set<Long> publisherIds = announcements.stream()
                .map(AnnouncementPO::getPublisherId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, SysUserPO> users = byId(
                publisherIds.isEmpty() ? List.of() : sysUserMapper.selectBatchIds(publisherIds),
                SysUserPO::getId);

        return announcements.stream()
                .map(po -> {
                    AnnouncementStatus status = AnnouncementStatus.of(po.getStatus());
                    return new AnnouncementListItem(
                            po.getId(),
                            po.getTitle(),
                            po.getContent(),
                            po.getPublisherId(),
                            displayName(users.get(po.getPublisherId())),
                            status.name(),
                            status.getLabel(),
                            Integer.valueOf(1).equals(po.getPinned()),
                            po.getCreatedAt(),
                            po.getUpdatedAt());
                })
                .toList();
    }

    private static <T> Map<Long, T> byId(Collection<T> rows, Function<T, Long> idOf) {
        return rows.stream().collect(Collectors.toMap(idOf, Function.identity(), (a, b) -> a));
    }

    private static String displayName(SysUserPO user) {
        if (user == null) {
            return null;
        }
        return user.getNickname() == null || user.getNickname().isBlank()
                ? user.getUsername()
                : user.getNickname();
    }
}
