package com.daytrace.application.dto;

import com.daytrace.domain.model.User;

import java.util.List;

/**
 * 用户信息视图对象（应用层输出模型）。
 *
 * <p>放在 {@code application.dto} 而不是 {@code interfaces.dto}：它是应用服务的返回值，
 * 属于内层。若放在接口层，就变成 {@code application → interfaces} 的反向依赖，
 * 与"依赖方向单向向内"直接冲突。接口层可以继续引用它（外层依赖内层是允许的）。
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
