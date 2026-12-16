package com.daytrace.application.event;

/**
 * 评论发表事件。
 *
 * <p>评论服务只管"评论已经写进库了"，至于要不要通知日记作者、用什么方式通知，
 * 是监听方的事 —— 与 {@code DiaryStatusChangedEvent} 同一套设计。
 *
 * @param diaryId     被评论的日记
 * @param diaryAuthorId 日记作者（通知接收者）
 * @param commentAuthorId 评论人（用来判断是否自己评自己）
 * @param commentId   评论主键
 * @param content     评论内容，用于通知正文摘要
 */
public record CommentCreatedEvent(
        Long diaryId,
        Long diaryAuthorId,
        Long commentAuthorId,
        Long commentId,
        String content
) {
}
