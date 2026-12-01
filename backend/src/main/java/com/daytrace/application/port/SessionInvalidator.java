package com.daytrace.application.port;

/**
 * 会话失效端口：让某用户已签发的全部令牌立刻不可用。
 *
 * <p>机制是「令牌版本号」：令牌里带 {@code tv}，与 {@code sys_user.token_version} 比对。
 * 版本号的自增由聚合根 {@code User.bumpTokenVersion()} 完成并落库；
 * 这个端口负责清掉缓存里的旧版本号，否则缓存会在 TTL（5 分钟）内继续放行旧令牌。
 *
 * <p>单独抽成端口的理由：应用层不该知道"版本号缓存在 Redis 里"这件事。
 * 换成进程内 Caffeine 或干脆去掉缓存，只需要替换实现。
 */
public interface SessionInvalidator {

    /**
     * @param userId 目标用户；为 {@code null} 时直接返回
     */
    void invalidateAll(Long userId);
}
