package com.daytrace.application.dto;

import java.util.List;

/**
 * 当前用户的授权信息（{@code GET /api/auth/me/permissions}）。
 *
 * <p>与 {@link MeVO} 的差别只在载荷大小：前端路由守卫在每次跳转时都需要权限码，
 * 但它不需要昵称、邮箱这些展示字段。单独给一个小接口，避免为了取权限把用户资料
 * 反复拉一遍。
 */
public record PermissionsVO(List<String> roles, List<String> permissions) {
}
