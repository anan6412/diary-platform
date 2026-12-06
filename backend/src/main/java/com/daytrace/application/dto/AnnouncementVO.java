package com.daytrace.application.dto;

import com.daytrace.application.query.AnnouncementListItem;

import java.time.LocalDateTime;

/**
 * 公告视图对象。
 *
 * <p>前台与管理端共用一份字段：状态、置顶位都直接给出，
 * 管理端据此渲染"下线/置顶"按钮，前台据此决定是否显示"已下线"提示。
 *
 * @param publisherName 发布人昵称，查不到用户时为 null
 */
public record AnnouncementVO(
        Long id,
        String title,
        String content,
        Long publisherId,
        String publisherName,
        String status,
        String statusLabel,
        boolean pinned,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static AnnouncementVO of(AnnouncementListItem item) {
        return new AnnouncementVO(
                item.id(),
                item.title(),
                item.content(),
                item.publisherId(),
                item.publisherName(),
                item.status(),
                item.statusLabel(),
                item.pinned(),
                item.createdAt(),
                item.updatedAt());
    }
}
