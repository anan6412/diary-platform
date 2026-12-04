package com.daytrace.application.query;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.DiaryStatus;

/**
 * 日记列表查询条件。
 *
 * <p>与 {@code UserListQuery} 一样，规范化写在构造函数里，任何入口（Controller、定时任务、
 * 测试脚本）进来都得到同一套合法参数。上限 100 与分页插件保持一致。
 *
 * @param authorId 限定作者，{@code null} 表示不限（仅管理端与公开流使用）
 * @param status   状态过滤，{@code null} 表示不限
 * @param tagId    标签过滤，走关联表子查询
 * @param keyword  标题 / 正文模糊匹配
 * @param scope    查询范围，决定数据权限
 */
public record DiarySearchQuery(
        int page,
        int size,
        String keyword,
        String status,
        Long tagId,
        Long authorId,
        DiarySearchScope scope
) {

    private static final int MAX_PAGE_SIZE = 100;

    public DiarySearchQuery {
        page = Math.max(page, 1);
        size = size <= 0 ? 10 : Math.min(size, MAX_PAGE_SIZE);
        keyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        status = normalizeStatus(status);
        scope = scope == null ? DiarySearchScope.OWN : scope;
    }

    /** 我的日记：强制带作者，前端无法通过改参数看到别人的草稿。 */
    public static DiarySearchQuery own(Long authorId, int page, int size, String keyword, String status, Long tagId) {
        return new DiarySearchQuery(page, size, keyword, status, tagId, authorId, DiarySearchScope.OWN);
    }

    /** 公开流：不接受作者与状态参数，状态固定为 PUBLISHED，避免前端传 status=DRAFT 试探。 */
    public static DiarySearchQuery publicFeed(int page, int size, String keyword, Long tagId) {
        return new DiarySearchQuery(page, size, keyword, DiaryStatus.PUBLISHED.name(), tagId, null,
                DiarySearchScope.PUBLIC);
    }

    /** 审核队列：只查待审核，按提交时间从早到晚（先来先审）。 */
    public static DiarySearchQuery pending(int page, int size, String keyword) {
        return new DiarySearchQuery(page, size, keyword, DiaryStatus.PENDING.name(), null, null,
                DiarySearchScope.PENDING);
    }

    public static DiarySearchQuery all(int page, int size, String keyword, String status, Long tagId) {
        return new DiarySearchQuery(page, size, keyword, status, tagId, null, DiarySearchScope.ALL);
    }

    /**
     * 状态入参校验：写错状态名（例如 {@code published} 大小写之外的拼写）直接 400，
     * 而不是静默当成"不限"返回一页无关数据。
     */
    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return DiaryStatus.of(status).name();
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "未知的日记状态：" + status);
        }
    }
}
