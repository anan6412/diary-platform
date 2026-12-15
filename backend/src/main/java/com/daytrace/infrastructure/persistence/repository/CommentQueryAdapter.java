package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.application.port.CommentQueryPort;
import com.daytrace.application.query.CommentListItem;
import com.daytrace.application.query.CommentSearchQuery;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.model.CommentStatus;
import com.daytrace.infrastructure.persistence.mapper.CommentMapper;
import com.daytrace.infrastructure.persistence.mapper.DiaryMapper;
import com.daytrace.infrastructure.persistence.mapper.SysUserMapper;
import com.daytrace.infrastructure.persistence.po.CommentPO;
import com.daytrace.infrastructure.persistence.po.DiaryPO;
import com.daytrace.infrastructure.persistence.po.SysUserPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 评论读模型查询实现。
 *
 * <p>列表要拼两样"评论表之外的东西"：评论人昵称、以及"当前查看者能不能删这条"。
 * 做法是<b>一条分页 SQL + 两次批量补数</b>（用户昵称、日记作者），而不是 JOIN：
 * <ul>
 *   <li>JOIN {@code sys_user} 拿昵称会让 SQL 与结果映射都变复杂，批量查只是一次 IN；</li>
 *   <li>日记作者单独批量查，用于算 canDelete —— 评论人和作者可能是两个人，
 *       而"我写的"和"我日记下的"都能删，两种都要覆盖。</li>
 * </ul>
 * 无论页大小多少，SQL 条数恒定为 3，不会随页码增长。
 */
@Repository
@RequiredArgsConstructor
public class CommentQueryAdapter implements CommentQueryPort {

    private final CommentMapper commentMapper;
    private final DiaryMapper diaryMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public PageResult<CommentListItem> search(CommentSearchQuery query) {
        QueryWrapper<CommentPO> wrapper = Wrappers.query();
        if (query.diaryId() != null) {
            wrapper.eq("diary_id", query.diaryId());
        }
        if (query.status() != null) {
            wrapper.eq("status", query.status());
        }
        wrapper.orderByDesc("created_at").orderByDesc("id");

        Page<CommentPO> page = commentMapper.selectPage(new Page<>(query.page(), query.size()), wrapper);
        List<CommentListItem> items = enrich(page.getRecords(), query.viewerId());
        return PageResult.of(items, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public Optional<CommentListItem> findById(Long commentId, Long viewerId) {
        if (commentId == null) {
            return Optional.empty();
        }
        CommentPO po = commentMapper.selectById(commentId);
        if (po == null) {
            return Optional.empty();
        }
        return enrich(List.of(po), viewerId).stream().findFirst();
    }

    private List<CommentListItem> enrich(List<CommentPO> comments, Long viewerId) {
        if (comments.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = comments.stream().map(CommentPO::getAuthorId).collect(Collectors.toSet());
        Map<Long, SysUserPO> users = byId(
                userIds.isEmpty() ? List.of() : sysUserMapper.selectBatchIds(userIds),
                SysUserPO::getId);

        Set<Long> diaryIds = comments.stream().map(CommentPO::getDiaryId).collect(Collectors.toSet());
        Map<Long, DiaryPO> diaries = byId(
                diaryIds.isEmpty() ? List.of() : diaryMapper.selectBatchIds(diaryIds),
                DiaryPO::getId);

        return comments.stream()
                .map(po -> {
                    DiaryPO diary = diaries.get(po.getDiaryId());
                    boolean canDelete = viewerId != null && (
                            viewerId.equals(po.getAuthorId()) ||
                            (diary != null && viewerId.equals(diary.getAuthorId())));
                    CommentStatus status = CommentStatus.of(po.getStatus());
                    return new CommentListItem(
                            po.getId(),
                            po.getDiaryId(),
                            po.getAuthorId(),
                            displayName(users.get(po.getAuthorId())),
                            po.getContent(),
                            status.name(),
                            status.getLabel(),
                            po.getCreatedAt(),
                            canDelete);
                })
                .toList();
    }

    private static <T> Map<Long, T> byId(List<T> rows, Function<T, Long> idOf) {
        return rows.stream().collect(Collectors.toMap(idOf, Function.identity(), (a, b) -> a));
    }

    /** 昵称优先，没填昵称退回登录名 —— 与 {@code ReportQueryAdapter} 同一规则。 */
    private static String displayName(SysUserPO user) {
        if (user == null) {
            return null;
        }
        return user.getNickname() == null || user.getNickname().isBlank()
                ? user.getUsername()
                : user.getNickname();
    }
}
