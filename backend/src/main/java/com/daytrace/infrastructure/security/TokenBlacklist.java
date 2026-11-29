package com.daytrace.infrastructure.security;

import com.daytrace.application.port.TokenRevocation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 令牌黑名单（Redis），实现应用层定义的 {@link TokenRevocation} 端口。
 *
 * <p>为什么必须有它：JWT 是自包含的，服务端没有会话状态，用户点"退出登录"后
 * 旧令牌在过期前**依然有效**。前端删掉 localStorage 里的 token 只能骗过自己，
 * 任何人拿着旧 token 直接调接口仍然能成功。要让旧令牌真正失效，只能维护一份
 * "已作废的 jti" 名单，并在每次鉴权时查一次。
 *
 * <p>键的 TTL 设为令牌剩余有效期：令牌自然过期后这个键就没有存在意义，
 * 让它自动消失，否则 Redis 里会堆积越来越多的垃圾键。
 *
 * <p><b>降级策略</b>：Redis 不可用时按"未拉黑"处理并打 warn，而不是让所有请求失败。
 * 这是一个刻意的可用性取舍——代价是 Redis 故障期间登出会短暂失效，收益是整个站点不至于全站 401。
 * 答辩若被问"Redis 挂了怎么办"，答案就在这里。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenBlacklist implements TokenRevocation {

    private static final String KEY_PREFIX = "auth:blacklist:";

    private final StringRedisTemplate redisTemplate;

    @Override
    public void revoke(String jti, long ttlSeconds) {
        if (jti == null || jti.isBlank() || ttlSeconds <= 0) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + jti, "1", Duration.ofSeconds(ttlSeconds));
            log.debug("令牌已作废：jti={}, ttl={}s", jti, ttlSeconds);
        } catch (RuntimeException e) {
            log.error("写入令牌黑名单失败（jti={}），登出状态可能未生效，请检查 Redis", jti, e);
        }
    }

    @Override
    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + jti));
        } catch (RuntimeException e) {
            log.warn("查询令牌黑名单失败，按未拉黑处理：{}", e.getMessage());
            return false;
        }
    }
}
