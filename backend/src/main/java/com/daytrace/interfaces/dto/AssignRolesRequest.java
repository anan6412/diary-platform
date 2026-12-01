package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * 分配角色请求体（覆盖式）。
 *
 * <p>语义是"最终状态"而不是"增量"：传 {@code [2,3]} 表示此人只保留 2、3 两个角色。
 * 覆盖式的好处是幂等——前端把勾选框的状态整体提交，重复请求结果一致。
 */
@Schema(description = "分配角色")
public record AssignRolesRequest(
        @Schema(description = "角色主键列表，至少一个", example = "[1, 2]")
        @NotEmpty(message = "至少需要分配一个角色")
        List<Long> roleIds
) {
}
