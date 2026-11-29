package com.daytrace.domain.model;

/**
 * 角色。
 *
 * @param id      主键
 * @param code    角色编码，如 {@code USER} / {@code REVIEWER}，与 {@code sys_role.code} 一致
 * @param name    展示名
 * @param builtIn 是否内置角色，内置角色不允许被删除
 */
public record Role(Long id, String code, String name, boolean builtIn) {

    public static final String USER = "USER";
    public static final String REVIEWER = "REVIEWER";
    public static final String OPERATOR = "OPERATOR";
    public static final String ADMIN = "ADMIN";

    public boolean isAdmin() {
        return ADMIN.equals(code);
    }
}
