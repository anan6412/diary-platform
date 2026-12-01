package com.daytrace.application.dto;

import com.daytrace.domain.model.Role;

import java.util.List;

/**
 * 角色视图（含已勾选的权限 ID）。
 *
 * <p>{@code permissionIds} 是权限矩阵页面的勾选状态来源：
 * 前端拿到「角色 × 全部权限点」两个集合就能画出完整的勾选矩阵，
 * 不需要为每个角色单独请求一次。
 *
 * @param builtIn       内置角色，权限集不允许修改
 * @param permissionIds 当前已授予的权限主键
 */
public record RoleVO(
        Long id,
        String code,
        String name,
        boolean builtIn,
        List<Long> permissionIds
) {

    public static RoleVO of(Role role, List<Long> permissionIds) {
        return new RoleVO(role.id(), role.code(), role.name(), role.builtIn(), permissionIds);
    }
}
