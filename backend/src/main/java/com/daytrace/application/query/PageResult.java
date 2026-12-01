package com.daytrace.application.query;

import java.util.List;

/**
 * 通用分页结果（应用层输出模型）。
 *
 * <p>{@code totalPages} 显式放在结构里，而不是让前端自己算：
 * 前端分散计算容易出现"最后一页判断差一"的分页越界，服务端算一次就够了。
 *
 * @param records    当前页数据
 * @param total      总记录数
 * @param page       当前页码，从 1 开始
 * @param size       每页条数
 * @param totalPages 总页数
 * @param <T>        记录类型
 */
public record PageResult<T>(
        List<T> records,
        long total,
        long page,
        long size,
        long totalPages
) {

    public static <T> PageResult<T> of(List<T> records, long total, long page, long size) {
        long safeSize = size <= 0 ? 1 : size;
        long pages = (total + safeSize - 1) / safeSize;
        return new PageResult<>(records, total, page, safeSize, pages);
    }

    public static <T> PageResult<T> empty(long page, long size) {
        return of(List.of(), 0L, page, size);
    }
}
