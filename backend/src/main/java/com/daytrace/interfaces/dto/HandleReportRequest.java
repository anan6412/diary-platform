package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 处理举报请求体。
 *
 * <p>{@code remark} 必填：无论判成立还是驳回，都要给举报人一个可读的结论。
 * 举报是有成本的行为（要写理由、要承担恶意举报的责任），平台给出"已处理"三个字
 * 就打发掉，等于鼓励大家以后别再举报。
 *
 * <p>{@code takedown} 只在"成立"时有效，且要求操作人另有 {@code diary:takedown} 权限。
 * 用 {@code Boolean} 而不是 {@code boolean}：不传时按"不联动下架"处理，
 * 避免调用方漏传字段而被默认当成"要删内容"。
 */
@Schema(description = "处理举报")
public record HandleReportRequest(

        @Schema(description = "处理说明，1~500 字", example = "经比对确属抄袭站外文章，已下架")
        @NotBlank(message = "处理说明不能为空")
        @Size(max = 500, message = "处理说明最多 500 个字")
        String remark,

        @Schema(description = "是否同时强制下架被举报日记（仅成立时有效）", example = "true")
        Boolean takedown
) {

    public boolean takedownRequested() {
        return Boolean.TRUE.equals(takedown);
    }
}
