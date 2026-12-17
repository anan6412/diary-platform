package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * 点赞/收藏请求体。
 *
 * <p>用户身份从令牌取，请求体只接受目标日记与互动类型，不接受 userId —— 避免冒充他人互动。
 * 类型用字符串而不是枚举直接绑定：非法值能走统一的 400 业务码，而不是被框架拒绝成 500。
 */
@Schema(description = "点赞或收藏（再点一次取消）")
public record ReactionRequest(

        @Schema(description = "目标日记 ID", example = "1")
        @NotNull(message = "日记 ID 不能为空")
        Long diaryId,

        @Schema(description = "互动类型：LIKE 点赞 / FAVORITE 收藏", example = "LIKE")
        @NotNull(message = "互动类型不能为空")
        String type
) {
}
