package com.daytrace.domain.model;

/**
 * 日记生命周期状态。
 *
 * <p>六个状态各对应一句人能听懂的话，避免"状态码 3 是什么意思"这种沟通成本：
 * <ul>
 *   <li>{@link #DRAFT} 草稿：只存在作者自己的列表里，从未送审；</li>
 *   <li>{@link #PENDING} 待审核：已进入审核队列，此时作者不能改内容，否则审核结论无效；</li>
 *   <li>{@link #PUBLISHED} 已发布：通过审核，出现在公开流；</li>
 *   <li>{@link #REJECTED} 已驳回：审核不通过，带驳回理由，可修改后重新提交；</li>
 *   <li>{@link #TAKEN_DOWN} 已下架：管理员强制下架，属终态，作者不能自行恢复；</li>
 *   <li>{@link #PRIVATE} 私密：曾经公开、后被作者收回，内容仅自己可见。</li>
 * </ul>
 *
 * <p>状态只描述"走到哪一步了"，能不能走下一步由 {@code DiaryStateMachine} 决定，
 * 两者分开是为了让转移规则可以单独测试，不必构造整个聚合。
 */
public enum DiaryStatus {

    DRAFT("草稿"),
    PENDING("待审核"),
    PUBLISHED("已发布"),
    REJECTED("已驳回"),
    TAKEN_DOWN("已下架"),
    PRIVATE("私密");

    private final String label;

    DiaryStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 从数据库字符串还原。
     *
     * <p>非法值直接抛异常而不是回落成 {@code DRAFT}：状态被写坏说明数据已经出问题，
     * 悄悄当成草稿会让"已发布内容突然从公开流消失"变成一桩查不出原因的悬案。
     */
    public static DiaryStatus of(String code) {
        if (code == null) {
            return DRAFT;
        }
        for (DiaryStatus status : values()) {
            if (status.name().equalsIgnoreCase(code.trim())) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知的日记状态：" + code);
    }
}
