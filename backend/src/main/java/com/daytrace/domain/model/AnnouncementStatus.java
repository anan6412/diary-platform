package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;

/**
 * 公告状态。
 *
 * <p>库里 {@code announcement.status} 是 {@code TINYINT}（1 发布 / 0 下线），
 * 这里用枚举承接，避免 {@code 1/0} 这种魔法值渗到业务代码里。
 *
 * <p>与日记状态机不同，公告只有"发布 ↔ 下线"两个可逆状态：
 * 公告没有审核流程，运营随时可以撤回，也随时可以重新挂出来。
 * 可逆性刻意放在这里说明 —— 它和 {@code DiaryStateMachine} 的严格单向约束不是一回事。
 */
public enum AnnouncementStatus {

    /** 已发布：前台可见，可被置顶。 */
    PUBLISHED(1, "已发布"),

    /** 已下线：前台不可见，管理端仍可查看与重新发布。 */
    OFFLINE(0, "已下线");

    private final int value;
    private final String label;

    AnnouncementStatus(int value, String label) {
        this.value = value;
        this.label = label;
    }

    public int getValue() {
        return value;
    }

    public String getLabel() {
        return label;
    }

    public boolean isPublished() {
        return this == PUBLISHED;
    }

    /**
     * 从库里的 TINYINT 还原。
     *
     * <p>null 按"已发布"处理，与建表语句 {@code DEFAULT 1} 保持一致；
     * 未知值直接抛错而不是静默退回，避免脏数据被当成正常公告展示出去。
     */
    public static AnnouncementStatus of(Integer value) {
        if (value == null) {
            return PUBLISHED;
        }
        for (AnnouncementStatus status : values()) {
            if (status.value == value) {
                return status;
            }
        }
        throw new BusinessException(ErrorCode.VALIDATION_ERROR, "未知的公告状态：" + value);
    }
}
