package com.daytrace.application.query;

import java.time.LocalDateTime;

/**
 * 审计日志查询条件。
 *
 * <p>和 {@code UserListQuery}、{@code DiarySearchQuery} 一致：<b>参数规范化写在构造函数里</b>，
 * 不管从 Controller、定时任务还是测试进来，拿到的一定是合法值。审计表只增不删，
 * 一条 {@code size=100000} 的请求足以把内存打满，所以上限必须在这里卡死。
 *
 * <p>{@code from}/{@code to} 传反了不报错，直接对调 —— 用户手输时间范围时前后颠倒很常见，
 * 为此返回 400 只会让人困惑。
 *
 * @param page    页码，从 1 开始
 * @param size    每页条数，1–100
 * @param module  模块精确匹配
 * @param userId  操作人精确匹配
 * @param success 成功/失败过滤，{@code null} 表示不限
 * @param keyword 对 uri / action / username 模糊匹配
 * @param from    起始时间（含）
 * @param to      结束时间（含）
 */
public record OperationLogQuery(
        int page,
        int size,
        String module,
        Long userId,
        Boolean success,
        String keyword,
        LocalDateTime from,
        LocalDateTime to
) {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_PAGE_SIZE = 20;

    public OperationLogQuery {
        page = Math.max(page, 1);
        size = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        module = blankToNull(module);
        keyword = blankToNull(keyword);
        if (from != null && to != null && from.isAfter(to)) {
            LocalDateTime earlier = to;
            to = from;
            from = earlier;
        }
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
