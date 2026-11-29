package com.daytrace.interfaces.dto;

import com.daytrace.domain.model.User;

import java.util.List;

/**
 * 用户信息视图对象。
 *
 * <p>刻意不包含 {@code passwordHash}、{@code tokenVersion}、{@code failedLoginCount} 等内部字段：
 * 响应体一旦序列化出去就收不回来，白名单式组装比"记得加 @JsonIgnore"可靠。
 */
public record UserVO(
        Long id,
        String username,
        String email,
        String nickname,
        String status,
        List<String> roles
) {

    public static UserVO of(User user, List<String> roleCodes) {
        return new UserVO(user.getId(), user.getUsername(), user.getEmail(), user.getNickname(),
                user.getStatus().name(), roleCodes);
    }
}
