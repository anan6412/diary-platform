package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 新建角色请求。
 *
 * <p>{@code code} 会由领域层转大写并校验格式。它不是展示名，而是权限判断的依据：
 * 新建之后 {@code @PreAuthorize("hasRole('CONTENT_EDITOR')")} 这类判断才能生效，
 * 所以一旦创建就不允许修改。
 */
@Schema(description = "新建角色")
public record CreateRoleRequest(

        @Schema(description = "角色编码，创建后不可修改；自动转大写", example = "CONTENT_EDITOR",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "角色编码不能为空")
        @Size(max = 30, message = "角色编码不能超过 30 个字符")
        String code,

        @Schema(description = "角色名称", example = "内容编辑", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "角色名称不能为空")
        @Size(max = 50, message = "角色名称不能超过 50 个字符")
        String name
) {
}
