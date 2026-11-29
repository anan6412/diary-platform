package com.daytrace.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 登录安全策略，绑定 {@code daytrace.login.*}。
 *
 * <p>放在 {@code application.config} 而不是基础设施层：这个策略被应用服务直接使用，
 * 如果定义在基础设施层，就成了 {@code application → infrastructure} 的反向依赖。
 * 原则是"谁使用，谁定义"，实现方（SecurityConfig）反过来引用它是允许的。
 *
 * @param maxFailedAttempts 连续失败多少次后锁定账号
 * @param lockMinutes       锁定时长（分钟）
 */
@ConfigurationProperties(prefix = "daytrace.login")
public record LoginProperties(int maxFailedAttempts, int lockMinutes) {

    public LoginProperties {
        if (maxFailedAttempts <= 0) {
            maxFailedAttempts = 5;
        }
        if (lockMinutes <= 0) {
            lockMinutes = 15;
        }
    }
}
