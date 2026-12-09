package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 站内通知。
 *
 * <p>它不是用户提交的数据，而是系统对某件事的结果的<b>转述</b>：审核通过、审核驳回、
 * 被下架、举报成立。因此它的校验策略和日记、举报完全不同 ——
 * <b>长度超限时截断，而不是抛异常</b>。
 *
 * <p>原因很实际：通知是在业务事务提交之后生成的副作用。如果这里因为"驳回理由太长"抛异常，
 * 主流程（审核已经通过）不会回滚，只是作者永远收不到通知，而错误日志里只有一行看不懂的堆栈。
 * 少半句话的通知，比"什么都没有"好得多。真正必须拦住的只有编程错误：没有接收者、没有类型。
 *
 * <p>{@code markRead()} 是幂等的：重复标记同一条不报错、不改变时间，因为前端"点一下变已读"
 * 这个动作在弱网下很可能发两次。
 */
@Getter
public class Notification {

    /** 与 {@code notification.title} 列宽一致。 */
    private static final int MAX_TITLE_LENGTH = 100;

    /** 与 {@code notification.content} 列宽一致。 */
    private static final int MAX_CONTENT_LENGTH = 500;

    /** 与 {@code notification.link} 列宽一致。 */
    private static final int MAX_LINK_LENGTH = 255;

    /** 与 {@code notification.biz_type} 列宽一致。 */
    private static final int MAX_BIZ_TYPE_LENGTH = 30;

    private final Long id;
    private final Long userId;
    private final NotificationType type;
    private final String title;
    private final String content;
    private final String link;
    private final String bizType;
    private final Long bizId;
    private final boolean read;
    private final LocalDateTime createdAt;

    private Notification(Long id, Long userId, NotificationType type, String title, String content,
                         String link, String bizType, Long bizId, boolean read, LocalDateTime createdAt) {
        this.id = id;
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.content = content;
        this.link = link;
        this.bizType = bizType;
        this.bizId = bizId;
        this.read = read;
        this.createdAt = createdAt;
    }

    /** 仓储还原，不做校验：库里已有的数据就是既成事实。 */
    public static Notification restore(Long id, Long userId, NotificationType type, String title,
                                       String content, String link, String bizType, Long bizId,
                                       boolean read, LocalDateTime createdAt) {
        return new Notification(id, userId, type, title, content, link, bizType, bizId, read, createdAt);
    }

    /**
     * 生成一条待发送的通知。
     *
     * @param userId  接收者，必填 —— 没有接收者的通知没有意义，那是日志不是通知
     * @param type    类型，必填；null 时落 {@link NotificationType#SYSTEM}
     * @param title   标题，必填；超长截断
     * @param content 正文，可空；超长截断
     * @param link    前端跳转路径，可空；超长截断
     * @param bizType 关联业务类型，可空
     * @param bizId   关联业务主键，可空
     */
    public static Notification create(Long userId, NotificationType type, String title, String content,
                                      String link, String bizType, Long bizId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "通知接收者不能为空");
        }
        String safeTitle = truncate(title, MAX_TITLE_LENGTH);
        if (safeTitle == null || safeTitle.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "通知标题不能为空");
        }
        return new Notification(null, userId, type == null ? NotificationType.SYSTEM : type,
                safeTitle, truncate(content, MAX_CONTENT_LENGTH), truncate(link, MAX_LINK_LENGTH),
                truncate(bizType, MAX_BIZ_TYPE_LENGTH), bizId, false, null);
    }

    /** 标记已读；已读状态不可逆，也不存在"标回未读"这种需求。 */
    public Notification markRead() {
        if (read) {
            return this;
        }
        return new Notification(id, userId, type, title, content, link, bizType, bizId, true, createdAt);
    }

    public boolean isUnread() {
        return !read;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
