package com.daytrace.application.port;

import java.util.List;

/**
 * 解析后的令牌（应用层视角）。
 *
 * <p>为什么不让应用层直接拿 jjwt 的 {@code Claims}：那样就等于把"令牌是 JWT"这件事
 * 钉死在业务代码里，将来换成不透明令牌（opaque token + Redis 查询）时，
 * 所有用到 {@code Claims} 的地方都要重写。这一个 record 就是那层隔离膜。
 *
 * @param userId          用户主键
 * @param username        登录名
 * @param roles           角色编码
 * @param permissions     权限码
 * @param tokenVersion    签发时的令牌版本
 * @param jti             令牌唯一标识
 * @param refreshToken    true 表示这是刷新令牌（不可用于访问业务接口）
 * @param remainingSeconds 剩余有效秒数
 */
public record ParsedToken(
        Long userId,
        String username,
        List<String> roles,
        List<String> permissions,
        int tokenVersion,
        String jti,
        boolean refreshToken,
        long remainingSeconds
) {
}
