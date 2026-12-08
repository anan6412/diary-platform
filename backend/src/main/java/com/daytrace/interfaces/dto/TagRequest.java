package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 新建 / 修改标签请求体。
 *
 * <p>新建与修改共用一个 DTO：两者的可写字段完全一致（名字 + 颜色），
 * 拆成两个类只会多一份重复注解。ID 走路径变量，请求体里不接受 ID。
 *
 * <p>{@code color} 允许为空 —— 前端没有配色时回落到默认色，
 * 但一旦传了就必须是 {@code #RRGGBB}：颜色名（red）与 rgba() 由浏览器各自解析，
 * 存进去之后前端没法统一处理。
 */
@Schema(description = "标签")
public record TagRequest(

        @Schema(description = "标签名，1~30 字", example = "日常", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "标签名不能为空")
        @Size(max = 30, message = "标签名最多 30 个字")
        String name,

        @Schema(description = "展示色值，#RRGGBB 格式，可空", example = "#378ADD")
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "颜色值需为 #RRGGBB 格式")
        String color
) {
}
