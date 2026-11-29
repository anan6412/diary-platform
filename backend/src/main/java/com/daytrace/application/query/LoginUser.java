package com.daytrace.application.query;

import java.util.List;

/**
 * 已认证用户（放在 SecurityContext 里的 principal）。
 *
 * <p>只带鉴权与展示必需的信息，全部来自令牌声明，因此**不查库**即可构造——
 * 这是无状态鉴权的关键：每个请求的鉴权开销只有一次签名校验。
 *
 * @param id                     用户主键
 * @param username               登录名
 * @param roles                  角色编码
 * @param permissions            权限码
 * @param jti                    本次令牌的唯一标识，登出时用于拉黑
 * @param expiresAtEpochSecond   令牌过期时间（秒），登出时用于计算黑名单 TTL
 */
public record LoginUser(
        Long id,
        String username,
        List<String> roles,
        List<String> permissions,
        String jti,
        long expiresAtEpochSecond
) {

    public boolean hasPermission(String code) {
        return permissions != null && permissions.contains(code);
    }

    public boolean hasRole(String roleCode) {
        return roles != null && roles.contains(roleCode);
    }
}
