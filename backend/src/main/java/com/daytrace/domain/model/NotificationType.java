package com.daytrace.domain.model;

/**
 * 站内通知的类型。
 *
 * <p>类型决定前端用什么颜色、什么图标、点进去跳哪里，所以它必须是一个受控枚举，
 * 不能让调用方随便传字符串 —— 否则数据库里迟早出现 {@code DIARY_APPROVE}（少了 D）
 * 这种"看着像、查不到"的值。
 *
 * <p>{@link #SYSTEM} 是兜底：库里存了一个当前代码不认识的值时（比如以后加了新类型又回滚），
 * 通知仍然要能显示出来，而不是让整个列表接口 500。
 */
public enum NotificationType {

    /** 日记审核通过，作者可见。 */
    DIARY_APPROVED("日记通过"),

    /** 日记被驳回，作者可见，正文里带驳回理由。 */
    DIARY_REJECTED("日记驳回"),

    /** 日记被强制下架。 */
    DIARY_TAKEN_DOWN("日记下架"),

    /** 自己提交的举报成立。 */
    REPORT_ACCEPTED("举报成立"),

    /** 自己提交的举报被驳回。 */
    REPORT_REJECTED("举报驳回"),

    /** 自己的日记收到新评论。 */
    COMMENT_RECEIVED("日记新评论"),

    /** 平台公告类通知（预留，当前公告未接通知）。 */
    ANNOUNCEMENT("平台公告"),

    /** 系统通知 / 未知类型兜底。 */
    SYSTEM("系统通知");

    private final String label;

    NotificationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 按名称还原，未知或空值回落到 {@link #SYSTEM}。
     *
     * <p>刻意不抛异常：这条路径读的是历史数据，一条脏数据不该让用户的通知列表整体打不开。
     */
    public static NotificationType of(String name) {
        if (name == null || name.isBlank()) {
            return SYSTEM;
        }
        for (NotificationType type : values()) {
            if (type.name().equalsIgnoreCase(name)) {
                return type;
            }
        }
        return SYSTEM;
    }
}
