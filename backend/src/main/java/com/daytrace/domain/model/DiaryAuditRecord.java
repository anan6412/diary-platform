package com.daytrace.domain.model;

import java.time.LocalDateTime;

/**
 * 审核流水（值对象，只增不改）。
 *
 * <p>为什么状态流转必须留痕：日记从提交到发布要经过两个人的手，出问题时需要回答
 * "谁在哪一刻把它放出去的、理由是什么"。只存日记的当前状态回答不了这个问题 ——
 * 状态会被覆盖，历史不会。
 *
 * <p>{@code operatorRole} 存的是**快照**而不是外键：审核员三个月后被降成普通用户，
 * 历史记录里那次操作仍然应该显示"由审核员执行"。用外键关联角色表会让历史随现在变化。
 *
 * @param fromStatus   变更前状态
 * @param toStatus     变更后状态
 * @param action       触发动作
 * @param operatorId   操作人
 * @param operatorRole 操作人角色快照，如 {@code REVIEWER}
 * @param remark       审核意见 / 驳回理由，可空
 */
public record DiaryAuditRecord(
        Long id,
        Long diaryId,
        DiaryStatus fromStatus,
        DiaryStatus toStatus,
        DiaryAction action,
        Long operatorId,
        String operatorRole,
        String remark,
        LocalDateTime createdAt
) {

    public static DiaryAuditRecord of(Long diaryId, DiaryStatus fromStatus, DiaryStatus toStatus,
                                      DiaryAction action, Long operatorId, String operatorRole,
                                      String remark) {
        return new DiaryAuditRecord(null, diaryId, fromStatus, toStatus, action,
                operatorId, normalizeRole(operatorRole), normalizeRemark(remark), null);
    }

    /** 角色快照兜底为 {@code UNKNOWN}，避免非空列因为调用方漏传而整条流水写不进去。 */
    private static String normalizeRole(String operatorRole) {
        return (operatorRole == null || operatorRole.isBlank()) ? "UNKNOWN" : operatorRole.trim();
    }

    private static String normalizeRemark(String remark) {
        if (remark == null || remark.isBlank()) {
            return null;
        }
        String value = remark.trim();
        // 列宽 500，超长直接截断而不是让整笔审核因为一句备注失败
        return value.length() > 500 ? value.substring(0, 500) : value;
    }
}
