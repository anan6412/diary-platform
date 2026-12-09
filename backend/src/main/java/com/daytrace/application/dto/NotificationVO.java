package com.daytrace.application.dto;

import com.daytrace.domain.model.Notification;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 站内通知展示对象。
 *
 * <p>同时给出 {@code type}（枚举名，供前端做映射）和 {@code typeLabel}（中文，供直接展示）：
 * 只给枚举名前端要自己维护一份翻译表，只给中文前端没法按类型加图标。
 *
 * <p>{@code bizType + bizId} 是"这条通知跟哪个业务对象有关"的弱引用 ——
 * 日记被作者删了之后通知仍然存在，点进去会 404，这是刻意的：
 * 通知记录的是"当时发生过这件事"，不应该随业务对象消失而消失。
 */
@Schema(description = "站内通知")
public record NotificationVO(
        @Schema(description = "通知主键", example = "1") Long id,
        @Schema(description = "类型枚举名", example = "DIARY_APPROVED") String type,
        @Schema(description = "类型中文名", example = "日记通过") String typeLabel,
        @Schema(description = "标题", example = "你的日记已通过审核") String title,
        @Schema(description = "正文，通常是审核意见或处理说明") String content,
        @Schema(description = "前端跳转路径", example = "/diaries/3") String link,
        @Schema(description = "关联业务类型", example = "DIARY") String bizType,
        @Schema(description = "关联业务主键", example = "3") Long bizId,
        @Schema(description = "是否已读") boolean read,
        @Schema(description = "创建时间") LocalDateTime createdAt
) {

    public static NotificationVO of(Notification notification) {
        return new NotificationVO(
                notification.getId(),
                notification.getType().name(),
                notification.getType().getLabel(),
                notification.getTitle(),
                notification.getContent(),
                notification.getLink(),
                notification.getBizType(),
                notification.getBizId(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}
