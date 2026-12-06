package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改公告请求体。
 *
 * <p>只改标题与正文；状态与置顶位有各自语义明确的接口，
 * 不塞进一个"大保存"里 —— 否则一次改文案的点击可能顺手把公告下线。
 */
@Schema(description = "修改公告")
public record UpdateAnnouncementRequest(

        @Schema(description = "公告标题，1~100 字")
        @NotBlank(message = "公告标题不能为空")
        @Size(max = 100, message = "公告标题最多 100 个字")
        String title,

        @Schema(description = "公告正文，1~20000 字")
        @NotBlank(message = "公告正文不能为空")
        @Size(max = 20000, message = "公告正文最多 20000 个字")
        String content
) {
}
