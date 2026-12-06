package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 发布公告请求体。
 *
 * <p>没有 pinned 字段：新公告一律"已发布、不置顶"，
 * 置顶是另一次显式操作（{@code POST /{id}/pin}），要留审计痕迹。
 * 发布人从令牌取，请求体里也不接受 publisherId，避免冒充运营。
 */
@Schema(description = "发布公告")
public record CreateAnnouncementRequest(

        @Schema(description = "公告标题，1~100 字", example = "关于清明假期服务安排的公告")
        @NotBlank(message = "公告标题不能为空")
        @Size(max = 100, message = "公告标题最多 100 个字")
        String title,

        @Schema(description = "公告正文，1~20000 字")
        @NotBlank(message = "公告正文不能为空")
        @Size(max = 20000, message = "公告正文最多 20000 个字")
        String content
) {
}
