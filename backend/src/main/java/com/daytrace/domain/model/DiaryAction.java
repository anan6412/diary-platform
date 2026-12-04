package com.daytrace.domain.model;

/**
 * 触发日记状态流转的动作。
 *
 * <p>{@code code} 用全小写，与 {@code diary_audit_record.action} 字段和种子数据保持一致，
 * 便于直接落库和用 SQL 做统计（例如"审核通过率 = approve / (approve + reject)"）。
 */
public enum DiaryAction {

    /** 作者提交公开申请。首次提交与驳回后重提是同一个动作，来源状态不同而已。 */
    SUBMIT("submit", "提交审核"),

    /** 作者在审核过程中撤回，回到草稿。 */
    WITHDRAW("withdraw", "撤回申请"),

    /** 审核员通过。 */
    APPROVE("approve", "审核通过"),

    /** 审核员驳回，必须带理由。 */
    REJECT("reject", "审核驳回"),

    /** 作者把已发布内容收回私密。 */
    UNPUBLISH("unpublish", "转为私密"),

    /** 管理员强制下架。 */
    TAKEDOWN("takedown", "强制下架");

    private final String code;
    private final String label;

    DiaryAction(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }
}
