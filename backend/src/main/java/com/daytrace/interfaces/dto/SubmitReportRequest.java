package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 提交举报请求体。
 *
 * <p>只收三个字段中的两个：举报人从登录态取，提交时间由数据库生成。
 * 多接一个 {@code reporterId} 就等于开了一个"替别人举报"的口子 —— 恶意举报的
 * 责任归属会立刻变得不可信。
 */
@Schema(description = "提交举报")
public record SubmitReportRequest(

        @Schema(description = "被举报日记 ID", example = "12")
        @NotNull(message = "被举报日记不能为空")
        @Positive(message = "被举报日记 ID 必须为正数")
        Long diaryId,

        @Schema(description = "举报理由，2~200 字", example = "这篇内容大段抄袭了站外文章")
        @NotBlank(message = "举报理由不能为空")
        @Size(min = 2, max = 200, message = "举报理由需在 2~200 字之间")
        String reason
) {
}
