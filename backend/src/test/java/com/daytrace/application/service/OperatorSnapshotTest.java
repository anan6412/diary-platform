package com.daytrace.application.service;

import com.daytrace.application.query.LoginUser;
import com.daytrace.domain.model.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 操作人角色快照测试。
 *
 * <p>规则只有一条：取权限最高的那个角色。流水里写"REVIEWER"能说明这次操作为什么被允许，
 * 写"USER,REVIEWER"反而让人不知道以哪个身份做的决定。
 */
class OperatorSnapshotTest {

    @Test
    @DisplayName("没有身份信息：记 UNKNOWN，不让流水因为角色为空写不进去")
    void unknownWhenNoRoles() {
        assertEquals("UNKNOWN", OperatorSnapshot.roleOf(null));
        assertEquals("UNKNOWN", OperatorSnapshot.roleOf(userWithRoles(null)));
        assertEquals("UNKNOWN", OperatorSnapshot.roleOf(userWithRoles(List.of())));
    }

    @Test
    @DisplayName("单角色：原样返回")
    void singleRole() {
        assertEquals(Role.USER, OperatorSnapshot.roleOf(userWithRoles(List.of(Role.USER))));
    }

    @Test
    @DisplayName("多角色：取权限最高的，与角色列表顺序无关")
    void picksHighestPriority() {
        assertEquals(Role.REVIEWER, OperatorSnapshot.roleOf(userWithRoles(List.of(Role.USER, Role.REVIEWER))));
        assertEquals(Role.ADMIN, OperatorSnapshot.roleOf(userWithRoles(List.of(Role.OPERATOR, Role.ADMIN))));
        assertEquals(Role.REVIEWER, OperatorSnapshot.roleOf(userWithRoles(List.of(Role.REVIEWER, Role.OPERATOR))));
    }

    @Test
    @DisplayName("非内置角色：回落为第一个，不返回 UNKNOWN")
    void fallsBackToFirstCustomRole() {
        assertEquals("AUDITOR", OperatorSnapshot.roleOf(userWithRoles(List.of("AUDITOR"))));
    }

    private static LoginUser userWithRoles(List<String> roles) {
        return new LoginUser(1L, "someone", roles, List.of(), "jti", 0L);
    }
}
