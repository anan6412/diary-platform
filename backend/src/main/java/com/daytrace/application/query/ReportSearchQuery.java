package com.daytrace.application.query;

import com.daytrace.domain.model.ReportStatus;

/**
 * 举报列表查询条件。
 *
 * <p>与 {@code DiarySearchQuery} 一样，规范化放在构造函数里：任何入口进来都得到同一套合法参数。
 * 上限 100 与 MyBatis-Plus 分页插件保持一致。
 *
 * @param reporterId 限定举报人；{@code null} 表示不限（仅审核端使用）
 * @param status     状态过滤；{@code null} 表示不限
 */
public record ReportSearchQuery(
        int page,
        int size,
        String status,
        Long reporterId
) {

    private static final int MAX_PAGE_SIZE = 100;

    public ReportSearchQuery {
        page = Math.max(page, 1);
        size = size <= 0 ? 10 : Math.min(size, MAX_PAGE_SIZE);
        status = normalizeStatus(status);
    }

    /** 我的举报：强制带举报人，前端改参数也看不到别人的单子。 */
    public static ReportSearchQuery mine(Long reporterId, int page, int size, String status) {
        return new ReportSearchQuery(page, size, status, reporterId);
    }

    /** 审核队列：不传状态时默认只看待处理 —— 审核员的日常就是处理新单。 */
    public static ReportSearchQuery queue(int page, int size, String status) {
        String normalized = (status == null || status.isBlank())
                ? ReportStatus.PENDING.name()
                : status;
        return new ReportSearchQuery(page, size, normalized, null);
    }

    public boolean isPendingOnly() {
        return ReportStatus.PENDING.name().equals(status);
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        return ReportStatus.of(status).name();
    }
}
