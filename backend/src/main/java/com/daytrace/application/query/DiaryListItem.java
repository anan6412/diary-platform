package com.daytrace.application.query;

import com.daytrace.domain.model.Tag;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 日记列表行（读模型）。
 *
 * <p>比详情少了正文，多了一个 {@code excerpt}：列表页只需要一眼能看懂的开头，
 * 把整段正文从数据库捞出来再在 Java 里截断，等于为了显示 60 个字传输几 KB。
 * 截断在 SQL 里用 {@code LEFT(content, 160)} 完成。
 *
 * @param excerpt 正文前 160 字，用于卡片预览
 */
public record DiaryListItem(
        Long id,
        String title,
        String excerpt,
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
