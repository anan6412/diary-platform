package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 重设角色权限的请求体（覆盖式）。
 *
 * <p>允许传空数组：那表示"收回这个角色的全部权限"。这与"没有传字段"必须区分开，
 * 所以是 {@code @NotNull} 而不是 {@code @NotEmpty}。
 */
@Schema(description = "重设角色权限")
public record ReplacePermissionsRequest(
        @Schema(description = "权限主键列表，可为空数组表示全部收回", example = "[1, 2, 3]")
        @NotNull(message = "permissionIds 不能为空，清空请传 []")
        List<Long> permissionIds
) {
}
