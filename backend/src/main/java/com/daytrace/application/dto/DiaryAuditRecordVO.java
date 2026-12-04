package com.daytrace.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 审核流水视图。
 *
 * <p>前端拿这组数据渲染时间线：谁、在什么时候、把日记从什么状态改成了什么、理由是什么。
 */
@Schema(description = "审核流水")
public record DiaryAuditRecordVO(
        @Schema(description = "流水主键") Long id,
        @Schema(description = "日记主键") Long diaryId,
        @Schema(description = "变更前状态") String fromStatus,
        @Schema(description = "变更后状态") String toStatus,
        @Schema(description = "动作码", example = "approve") String action,
        @Schema(description = "动作中文名", example = "审核通过") String actionLabel,
        @Schema(description = "操作人") Long operatorId,
        @Schema(description = "操作人角色快照") String operatorRole,
        @Schema(description = "审核意见 / 驳回理由") String remark,
        @Schema(description = "发生时间") LocalDateTime createdAt
) {
}
