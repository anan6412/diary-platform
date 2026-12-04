package com.daytrace.application.service;

import com.daytrace.application.query.LoginUser;
import com.daytrace.domain.model.Role;

import java.util.List;

/**
 * 操作人角色快照工具。
 *
 * <p>审核流水里要存"这个人是以什么身份操作的"。用户可能同时有 REVIEWER 和 USER 两个角色，
 * 这时候应该记 REVIEWER —— 因为这次操作之所以被允许，靠的是审核权限。
 *
 * <p>按 {@code ADMIN > REVIEWER > OPERATOR > USER} 取"权限最高的那个"，而不是记全部角色：
 * 流水要回答的是"谁以什么身份做的决定"，一串角色列表反而看不出重点。
 */
final class OperatorSnapshot {

    private static final List<String> PRIORITY = List.of(
            Role.ADMIN, Role.REVIEWER, Role.OPERATOR, Role.USER);

    private OperatorSnapshot() {
    }

    static String roleOf(LoginUser operator) {
        if (operator == null || operator.roles() == null || operator.roles().isEmpty()) {
            return "UNKNOWN";
        }
        for (String candidate : PRIORITY) {
            if (operator.roles().contains(candidate)) {
                return candidate;
            }
        }
        return operator.roles().get(0);
    }
}
