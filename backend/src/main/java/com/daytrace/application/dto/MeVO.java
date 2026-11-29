package com.daytrace.application.dto;

import com.daytrace.domain.model.User;

import java.util.List;

/**
 * 当前登录用户视图（{@code GET /api/auth/me}）。
 *
 * <p>与 {@link UserVO} 的区别：这里额外带上权限码，供前端做按钮级的前置隐藏；
 * 但**前端隐藏不等于安全**，后端每个接口仍然要用 {@code @PreAuthorize} 独立校验。
 */
public record MeVO(
        Long id,
        String username,
        String email,
        String nickname,
        List<String> roles,
        List<String> permissions
) {

    public static MeVO of(User user, List<String> roles, List<String> permissions) {
        return new MeVO(user.getId(), user.getUsername(), user.getEmail(), user.getNickname(),
                roles, permissions);
    }
}
