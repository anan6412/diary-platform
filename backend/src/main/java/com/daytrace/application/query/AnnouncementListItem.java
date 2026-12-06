package com.daytrace.application.query;

import java.time.LocalDateTime;

/**
 * 公告列表行（读模型）。
 *
 * <p>比表多一个 {@code publisherName}：管理端列表上"谁发的"必须是一句话，
 * 不能让运营对着一个 ID 去查用户表。与 {@code ReportListItem} 的昵称补数同一套路。
 *
 * @param status       PUBLISHED / OFFLINE
 * @param statusLabel  中文状态，前端不再维护一份映射表
 * @param pinned       true 表示置顶
 */
public record AnnouncementListItem(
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
}
