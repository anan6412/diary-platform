package com.daytrace.domain.model;

/**
 * 权限点，粒度到「操作」而非「菜单」。
 *
 * <p>{@code code} 是前后端唯一的契约字符串：后端 {@code @PreAuthorize("hasAuthority('diary:audit')")}
 * 与前端路由的 {@code meta.permission} 必须完全一致，不做任何转换。
 *
 * @param id     主键
 * @param code   权限码，形如 {@code diary:audit}
 * @param name   展示名
 * @param module 所属模块，用于前端分组显示
 */
public record Permission(Long id, String code, String name, String module) {
}
