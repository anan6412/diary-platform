package com.daytrace.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 日记详情视图。
 *
 * <p>{@code allowedActions} 是详情接口的一个刻意设计：把状态机算出的"接下来能做什么"
 * 一并返回，前端按动作渲染按钮即可。这样新增一个状态时，只需要改后端的状态机，
 * 不会出现"后端允许但前端没有入口"或者"前端有按钮但点了 409"的错位。
 */
@Schema(description = "日记详情")
public record DiaryDetailVO(
        @Schema(description = "日记主键") Long id,
        @Schema(description = "作者主键") Long authorId,
        @Schema(description = "标题") String title,
        @Schema(description = "正文") String content,
        @Schema(description = "AI 摘要") String summary,
        @Schema(description = "AI 情绪标签") String mood,
        @Schema(description = "状态码") String status,
        @Schema(description = "状态中文名") String statusLabel,
        @Schema(description = "是否对外可见") boolean publicVisible,
        @Schema(description = "日记归属日期") LocalDate diaryDate,
        @Schema(description = "字数") int wordCount,
        @Schema(description = "标签") List<TagVO> tags,
        @Schema(description = "当前可执行的动作", example = "[\"SUBMIT\"]") List<String> allowedActions,
        @Schema(description = "发布时间") LocalDateTime publishedAt,
        @Schema(description = "创建时间") LocalDateTime createdAt,
        @Schema(description = "更新时间") LocalDateTime updatedAt
) {
}
