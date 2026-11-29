package com.daytrace.application.port;

/**
 * 令牌作废端口。
 *
 * <p>登出与刷新令牌轮换都需要"让某个 jti 立刻失效、并判断它是否已失效"。
 * 应用层不关心它是 Redis 黑名单还是数据库表，只声明这两个能力。
 */
public interface TokenRevocation {

    /**
     * 作废一个令牌。
     *
     * @param jti        令牌唯一标识
     * @param ttlSeconds 该令牌的剩余有效秒数；≤0 表示已自然过期，无需登记
     */
    void revoke(String jti, long ttlSeconds);

    /** 该令牌是否已被作废。 */
    boolean isRevoked(String jti);
}
