package com.daytrace.application.port;

import java.util.List;

/**
 * 令牌载荷（应用层与基础设施层之间的数据契约）。
 *
 * <p>存在的理由：如果让应用服务直接调 {@code JwtTokenProvider#issue}，就变成
 * {@code application → infrastructure} 的反向依赖，届时"换成 OAuth2 或换成 Redis 会话"
 * 都要改应用层。用这个端口对象隔开，具体实现可以任意替换。
 *
 * @param userId       用户主键
 * @param username     登录名
 * @param roles        角色编码
 * @param permissions  权限码
 * @param tokenVersion 令牌版本
 */
public record TokenPayload(
        Long userId,
        String username,
        List<String> roles,
        List<String> permissions,
        int tokenVersion
) {
}
