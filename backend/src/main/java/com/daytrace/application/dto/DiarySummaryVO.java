package com.daytrace.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 日记列表行视图。
 *
 * <p>{@code statusLabel} 与 {@code editable} 都是服务端算好给前端的：
 * 状态码到中文文案的映射只应该存在一处，否则「已驳回」在列表页叫驳回、在详情页叫未通过，
 * 用户会以为是两种状态。
 */
@Schema(description = "日记列表行")
public record DiarySummaryVO(
        @Schema(description = "日记主键") Long id,
        @Schema(description = "标题") String title,
        @Schema(description = "正文前 160 字，用于卡片预览") String excerpt,
        @Schema(description = "AI 情绪标签") String mood,
        @Schema(description = "状态码", example = "DRAFT") String status,
        @Schema(description = "状态中文名", example = "草稿") String statusLabel,
        @Schema(description = "是否对外可见") boolean publicVisible,
        @Schema(description = "日记归属日期") LocalDate diaryDate,
        @Schema(description = "字数") int wordCount,
        @Schema(description = "标签") List<TagVO> tags,
        @Schema(description = "发布时间") LocalDateTime publishedAt,
        @Schema(description = "创建时间") LocalDateTime createdAt,
        @Schema(description = "更新时间") LocalDateTime updatedAt
) {
}
