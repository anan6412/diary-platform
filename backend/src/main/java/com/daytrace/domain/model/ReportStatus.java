package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;

/**
 * 举报单状态。
 *
 * <p>只有三个值，且是<b>单向终态</b>：待处理 →（成立 | 驳回），处理之后不能再改。
 * 这一点和日记状态机不同 —— 日记可以来回流转（驳回还能重提），举报一旦判过
 * 就代表"平台已经作出结论"，允许改判等于让结论失去重量。
 *
 * <p>没有单独的"处理中"状态：举报量小的时候，"有人点了接单"这件事没有对账价值，
 * 多一个状态只会让审核员多一步点击。
 */
public enum ReportStatus {

    /** 待处理：刚提交，还没人看。 */
    PENDING("待处理"),

    /** 已成立：核实违规，通常会联动下架被举报日记。 */
    ACCEPTED("已成立"),

    /** 已驳回：核实不违规。 */
    REJECTED("已驳回");

    private final String label;

    ReportStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 是否已作出结论。终态判定集中在这里，避免各处散落 {@code status != PENDING}。 */
    public boolean isHandled() {
        return this != PENDING;
    }

    /**
     * 字符串还原。
     *
     * <p>写错状态名直接抛参数错误，而不是静默退回 PENDING ——
     * 静默退回会让"查已处理的举报"变成"查待处理"，前端拿到一页错数据还以为查对了。
     */
    public static ReportStatus of(String value) {
        if (value == null || value.isBlank()) {
            return PENDING;
        }
        for (ReportStatus status : values()) {
            if (status.name().equalsIgnoreCase(value.trim())) {
                return status;
            }
        }
        throw new BusinessException(ErrorCode.VALIDATION_ERROR, "未知的举报状态：" + value);
    }
}
