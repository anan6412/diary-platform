package com.daytrace.application.query;

import com.daytrace.domain.model.Tag;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 日记详情（读模型）。
 *
 * <p>详情页要显示正文、标签和时间线，因此字段比列表行完整；但仍然不含 {@code deleted}
 * 这类存储细节 —— 读模型是对外的视图，不是表结构的镜像。
 */
public record DiaryDetail(
        Long id,
        Long authorId,
        String title,
        String content,
        String summary,
        String mood,
        String status,
        boolean publicVisible,
        LocalDate diaryDate,
        int wordCount,
        List<Tag> tags,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
