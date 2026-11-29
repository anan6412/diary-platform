package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 刷新令牌请求。
 */
@Schema(description = "刷新令牌请求")
public record RefreshTokenRequest(

        @Schema(description = "登录时返回的 refreshToken", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "刷新令牌不能为空")
        String refreshToken
) {
}
