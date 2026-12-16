package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 发表评论请求。
 *
 * <p>字段级校验（非空、长度）在这里做，业务级校验（日记是否可评论）在领域服务做 ——
 * 两层各管一段，前端拿到的是明确的 400，而不是进到业务层才失败。
 */
@Schema(description = "发表评论请求")
public record CreateCommentRequest(
        @Schema(description = "被评论的日记ID", required = true)
        @NotNull(message = "日记ID不能为空")
        Long diaryId,

        @Schema(description = "评论内容，1~500字", required = true)
        @NotNull(message = "评论内容不能为空")
        @Size(min = 1, max = 500, message = "评论内容需在 1~500 字之间")
        String content
) {
}
