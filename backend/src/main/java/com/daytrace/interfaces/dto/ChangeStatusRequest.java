package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * 启用 / 禁用账号的请求体。
 *
 * <p>用 {@code Boolean} 而不是 {@code boolean}：基本类型反序列化时缺字段会静默变成
 * {@code false}（意味着"禁用"），一次漏传参数就把人封了。包装类型配合 {@code @NotNull}
 * 能让缺字段直接变成 400。
 */
@Schema(description = "账号状态变更")
public record ChangeStatusRequest(
        @Schema(description = "true 启用，false 禁用", example = "false")
        @NotNull(message = "enabled 不能为空")
        Boolean enabled
) {
}
