package com.daytrace.application.query;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户列表行（读模型）。
 *
 * <p>与 {@code UserVO} 的区别：这是给管理后台用的，需要看到账号健康度
 * （是否锁定、失败次数、最近登录），但不能出现密码哈希与令牌版本。
 * 读写分开建模，避免"一个 VO 打天下"导致字段越来越多、越界泄漏。
 *
 * @param status            {@code ACTIVE} / {@code DISABLED}
 * @param locked            当前是否处于登录锁定期（锁定按时间自动过期，不是持久状态）
 * @param failedLoginCount 连续失败次数，管理员可据此判断是否有人在爆破
 * @param roles             角色编码
 */
public record UserListItem(
        Long id,
        String username,
        String email,
        String nickname,
        String status,
        boolean locked,
        int failedLoginCount,
        List<String> roles,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt
) {
}
