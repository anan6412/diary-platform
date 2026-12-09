package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 修改角色请求。
 *
 * <p>只有名称：编码不可改（见 {@link CreateRoleRequest}），内置标记不可改，
 * 权限集有独立的 {@code PUT /roles/{id}/permissions}。一个接口只干一件事，
 * 出错时才能准确说清是哪一步。
 */
@Schema(description = "修改角色名称")
public record UpdateRoleRequest(

        @Schema(description = "新的角色名称", example = "内容编辑", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "角色名称不能为空")
        @Size(max = 50, message = "角色名称不能超过 50 个字符")
        String name
) {
}
