package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;

/**
 * 评论状态。
 *
 * <p>评论只有两个状态：VISIBLE（前台可见）和 HIDDEN（被隐藏）。
 * 与日记状态机不同，这里刻意只留单向一路 —— 隐藏是平台对违规内容的处置结论，
 * 一旦允许 HIDDEN → VISIBLE 随意恢复，就等于给"先违规再洗白"开了后门：
 * 审核员刚隐藏的评论，作者或另一个运营随手一点又挂回前台，处置失去意义。
 *
 * <p>库里是 VARCHAR(20)，用枚举承接，避免魔法字符串渗进业务代码。
 */
public enum CommentStatus {

    /** 可见：正常展示在日记评论区。 */
    VISIBLE("可见"),

    /** 已隐藏：前台不可见，管理端仍可查看，留档可追溯。 */
    HIDDEN("已隐藏");

    private final String label;

    CommentStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isVisible() {
        return this == VISIBLE;
    }

    /** 从库里的字符串还原；null 按可见处理，与建表 DEFAULT 保持一致。 */
    public static CommentStatus of(String value) {
        if (value == null || value.isBlank()) {
            return VISIBLE;
        }
        for (CommentStatus status : values()) {
            if (status.name().equalsIgnoreCase(value)) {
                return status;
            }
        }
        throw new BusinessException(ErrorCode.VALIDATION_ERROR, "未知的评论状态：" + value);
    }
}
