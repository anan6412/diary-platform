package com.daytrace.application.dto;

import com.daytrace.domain.model.Tag;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 标签展示对象。
 *
 * <p>只出 {@code id/name/color} 三个字段：前端标签选择器与日记卡片都只需要这些。
 */
@Schema(description = "标签")
public record TagVO(
        @Schema(description = "标签主键", example = "1") Long id,
        @Schema(description = "标签名", example = "日常") String name,
        @Schema(description = "展示色值", example = "#378ADD") String color
) {

    public static TagVO of(Tag tag) {
        return new TagVO(tag.id(), tag.name(), tag.color());
    }
}
