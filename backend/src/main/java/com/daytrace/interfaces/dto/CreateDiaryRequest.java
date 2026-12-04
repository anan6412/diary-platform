package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 新建日记请求体。
 *
 * <p>这里只做"格式"校验（非空、长度、日期不能是未来），业务规则（状态、归属、标签是否存在）
 * 在领域层与应用层判断。DTO 里塞业务判断会导致同一规则在 Controller 和 Service 各写一遍。
 *
 * <p>刻意不接收 {@code authorId}：作者只能从登录态取，这是防"替别人发日记"最直接的一道门。
 */
@Schema(description = "新建日记")
public record CreateDiaryRequest(
        @Schema(description = "标题，最多 100 字", example = "立冬后的第一个早晨")
        @NotBlank(message = "标题不能为空")
        @Size(max = 100, message = "标题最多 100 个字")
        String title,

        @Schema(description = "正文，最多 20000 字")
        @NotBlank(message = "正文不能为空")
        @Size(max = 20000, message = "正文最多 20000 个字")
        String content,

        @Schema(description = "日记归属日期，不传默认今天，支持补写过去", example = "2026-12-04")
        @PastOrPresent(message = "日记日期不能晚于今天")
        LocalDate diaryDate,

        @Schema(description = "是否希望公开；为 true 时仍需提交审核", example = "true")
        Boolean publicVisible,

        @Schema(description = "标签 ID，最多 5 个", example = "[1, 3]")
        @Size(max = 5, message = "最多选择 5 个标签")
        List<Long> tagIds
) {
}
