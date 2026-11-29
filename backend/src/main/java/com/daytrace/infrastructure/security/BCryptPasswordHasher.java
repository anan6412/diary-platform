package com.daytrace.infrastructure.security;

import com.daytrace.domain.service.PasswordHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 基于 Spring Security {@link PasswordEncoder} 的密码哈希实现。
 *
 * <p>实际算法由容器里的 {@code PasswordEncoder} Bean 决定（当前为 BCrypt，强度 10）。
 * 这样以后要换成 Argon2，只需换 Bean，应用层与领域层零改动。
 */
@Component
@RequiredArgsConstructor
public class BCryptPasswordHasher implements PasswordHasher {

    private final PasswordEncoder passwordEncoder;

    @Override
    public String encode(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    @Override
    public boolean matches(String rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null || encodedPassword.isBlank()) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }
}
