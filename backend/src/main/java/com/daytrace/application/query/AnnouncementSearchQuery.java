package com.daytrace.application.query;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.AnnouncementStatus;

import java.util.Locale;

/**
 * 公告列表查询条件。
 *
 * <p>规范化放在构造函数里：page 至少 1、size 落在 1~100（与分页插件一致），
 * 这样 Controller 只需要透传参数，不必重复校验。
 *
 * @param status      状态过滤；{@code null} 表示不限（仅管理端）
 * @param pinnedOnly  true 表示只看置顶
 * @param keyword     标题关键字；{@code null} 或空白表示不过滤
 */
public record AnnouncementSearchQuery(
        int page,
        int size,
        AnnouncementStatus status,
        boolean pinnedOnly,
        String keyword
) {

    private static final int MAX_PAGE_SIZE = 100;

    public AnnouncementSearchQuery {
        page = Math.max(page, 1);
        size = size <= 0 ? 10 : Math.min(size, MAX_PAGE_SIZE);
        keyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
    }

    /** 前台列表：只能看到已发布，不展示下线内容。 */
    public static AnnouncementSearchQuery published(int page, int size) {
        return new AnnouncementSearchQuery(page, size, AnnouncementStatus.PUBLISHED, false, null);
    }

    /** 前台置顶区：已发布 + 置顶。 */
    public static AnnouncementSearchQuery pinned(int page, int size) {
        return new AnnouncementSearchQuery(page, size, AnnouncementStatus.PUBLISHED, true, null);
    }

    /** 管理端列表：状态可选，支持关键字与置顶筛选。 */
    public static AnnouncementSearchQuery admin(
            int page, int size, String status, Boolean pinnedOnly, String keyword) {
        return new AnnouncementSearchQuery(page, size, parseStatus(status),
                Boolean.TRUE.equals(pinnedOnly), keyword);
    }

    /**
     * 状态入参解析：大小写不敏感；写错状态名直接 400，而不是让它冒成 500。
     *
     * <p>{@code Enum.valueOf} 抛的是 {@link IllegalArgumentException}，
     * 全局异常处理没有针对它的分支，会落到 {@code Exception} 兜底变成"系统内部错误"，
     * 客户端拿不到"是参数写错了"这个信息。与 {@code DiarySearchQuery#normalizeStatus} 保持一致口径。
     */
    private static AnnouncementStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String value = status.trim().toUpperCase(Locale.ROOT);
        try {
            return AnnouncementStatus.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "未知的公告状态：" + status);
        }
    }
}
