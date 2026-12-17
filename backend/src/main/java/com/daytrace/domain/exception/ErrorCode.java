package com.daytrace.domain.exception;

import lombok.Getter;

/**
 * 业务错误码。
 *
 * <p>延续 HTTP 状态语义：{@code httpStatus} 决定响应状态行，{@code code} 是给前端做分支判断的细粒度业务码。
 * 4xx 开头表示客户端可自行修正，5xx 表示服务端问题。
 */
@Getter
public enum ErrorCode {

    /* ---------- 通用 ---------- */
    VALIDATION_ERROR(400, 40000, "参数校验失败"),
    UNAUTHORIZED(401, 40100, "未登录或登录状态已失效"),
    FORBIDDEN(403, 40300, "无权访问该资源"),
    NOT_FOUND(404, 40400, "资源不存在"),
    METHOD_NOT_ALLOWED(405, 40500, "请求方法不支持"),
    INTERNAL_ERROR(500, 50000, "服务内部错误"),

    /* ---------- 账号 ---------- */
    USERNAME_EXISTS(409, 40901, "用户名已被占用"),
    EMAIL_EXISTS(409, 40902, "邮箱已被占用"),
    WEAK_PASSWORD(400, 40001, "密码强度不足"),
    ACCOUNT_DISABLED(403, 40301, "账号已被禁用"),
    ACCOUNT_LOCKED(423, 42301, "账号已被锁定，请稍后再试"),
    BAD_CREDENTIALS(401, 40101, "用户名或密码错误"),

    /* ---------- 权限 ---------- */
    ROLE_NOT_FOUND(404, 40401, "角色不存在"),
    USER_NOT_FOUND(404, 40403, "用户不存在"),
    CANNOT_OPERATE_SELF(403, 40303, "不能对自己的账号执行该操作"),
    LAST_ADMIN_PROTECTED(409, 40904, "系统至少需要保留一个可用的管理员"),
    BUILT_IN_ROLE_PROTECTED(409, 40905, "内置角色的权限不可修改"),

    /* ---------- 日记 ---------- */
    DIARY_NOT_FOUND(404, 40402, "日记不存在"),
    DIARY_NOT_OWNED(403, 40302, "只能操作自己创建的日记"),
    ILLEGAL_STATE_TRANSITION(409, 40903, "当前状态不允许该操作"),
    DIARY_NOT_VISIBLE(403, 40304, "该日记未公开，无权查看"),
    CANNOT_AUDIT_OWN_DIARY(403, 40305, "不能审核自己提交的日记"),
    REJECT_REASON_REQUIRED(400, 40002, "驳回时必须填写理由"),
    TAG_NOT_FOUND(404, 40404, "标签不存在"),

    /* ---------- 举报 ---------- */
    REPORT_REASON_REQUIRED(400, 40003, "举报必须填写理由"),
    REPORT_REMARK_REQUIRED(400, 40004, "处理举报时必须填写处理说明"),
    REPORT_NOT_FOUND(404, 40405, "举报记录不存在"),
    CANNOT_REPORT_OWN_DIARY(403, 40306, "不能举报自己的日记"),
    REPORT_NOT_OWNED(403, 40307, "只能查看自己提交的举报"),
    CANNOT_HANDLE_OWN_REPORT(403, 40308, "不能处理自己提交的举报"),
    DUPLICATE_REPORT(409, 40906, "你已经举报过这篇日记"),
    REPORT_ALREADY_HANDLED(409, 40907, "该举报已处理，不能重复处理"),
    DIARY_NOT_REPORTABLE(409, 40908, "只能举报已公开的日记"),

    /* ---------- 公告 ---------- */
    ANNOUNCEMENT_NOT_FOUND(404, 40409, "公告不存在"),
    ANNOUNCEMENT_NOT_PUBLISHED(409, 40909, "公告未发布，不能置顶"),

    /* ---------- 标签（运营维护） ---------- */
    /** 重名判断含已软删除的标签：{@code uk_tag_name} 唯一索引不带 {@code deleted} 列。 */
    TAG_NAME_EXISTS(409, 40910, "标签名已被占用"),

    /* ---------- 账号自助 ---------- */
    WRONG_OLD_PASSWORD(400, 40005, "原密码不正确"),

    /* ---------- 站内通知 ---------- */
    /**
     * 通知不存在或不属于本人 —— 两种情况共用一条文案。
     * 区分开会让人可以拿别人的通知 ID 试探"这条存在吗"。
     */
    NOTIFICATION_NOT_FOUND(404, 40410, "通知不存在"),

    /* ---------- 角色增删改（后台） ---------- */
    ROLE_CODE_EXISTS(409, 40911, "角色编码已被占用"),
    ROLE_IN_USE(409, 40912, "该角色下仍有用户，请先调整这些用户的角色"),
    BUILT_IN_ROLE_IMMUTABLE(409, 40913, "内置角色不可删除"),
    ROLE_ADMIN_PROTECTED(409, 40914, "超级管理员角色不可删除"),

    /* ---------- 限流 ---------- */
    /**
     * 触发限流。用 429 而不是 403：这不是"你没有权限"，而是"你有权限但现在太频繁"，
     * 带上 {@code Retry-After} 前端才知道该等多久。
     */
    RATE_LIMITED(429, 42901, "操作过于频繁，请稍后再试"),

    /* ---------- 点赞与收藏 ---------- */
    REACTION_TYPE_INVALID(400, 40008, "互动类型只能是 LIKE 或 FAVORITE"),
    REACTION_NOT_ALLOWED_ON_OWN(403, 40310, "不能给自己的日记点赞或收藏"),
    REACTION_DIARY_NOT_AVAILABLE(409, 40917, "只能点赞或收藏已公开且未收回的日记"),

    /* ---------- AI 能力 ---------- */
    /** AI 上游不可用（未配 Key、超时、限流等）。明确告知而不是假装成功。 */
    AI_UNAVAILABLE(503, 50301, "AI 服务暂时不可用，请稍后再试"),
    /** 日记正文为空，没有可分析的内容。 */
    AI_NO_CONTENT(400, 40006, "日记正文为空，没有可分析的内容"),

    /* ---------- 评论 ---------- */
    COMMENT_CONTENT_REQUIRED(400, 40007, "评论内容不能为空"),
    COMMENT_NOT_FOUND(404, 40411, "评论不存在"),
    COMMENT_NOT_OWNED(403, 40309, "只能删除自己的评论或自己日记下的评论"),
    COMMENT_DIARY_NOT_COMMENTABLE(409, 40915, "只能评论已公开且未收回的日记"),
    COMMENT_ALREADY_HIDDEN(409, 40916, "该评论已被隐藏，不能重复隐藏");

    private final int httpStatus;
    private final int code;
    private final String message;

    ErrorCode(int httpStatus, int code, String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }
}
