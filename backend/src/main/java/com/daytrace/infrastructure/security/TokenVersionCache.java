package com.daytrace.infrastructure.security;

import com.daytrace.domain.model.User;
import com.daytrace.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 令牌版本缓存。
 *
 * <p>背景：只在 Redis 里拉黑 jti 解决不了「用户在另一台设备被管理员禁用」的场景——
 * 管理员不知道对方手里的 jti 是什么。所以每个令牌额外带一个 {@code tv}（tokenVersion），
 * 与数据库里 {@code sys_user.token_version} 比对，不一致即失效。禁用、改密、改角色时
 * 服务端把 {@code token_version + 1}，该用户全部历史令牌同时作废。
 *
 * <p>为什么不每次请求都查库：鉴权是最高频的操作，每个请求多一次主键查询在压测时很显眼。
 * 这里用 5 分钟 TTL 的缓存兜住，写操作后主动 evict，最坏情况下有 5 分钟的失效延迟——
 * 这个延迟是可以接受的，因为真正的"立即失效"由 Redis 黑名单负责（登出场景），
 * 版本号只兜"被动失效"（管理员操作）的场景。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenVersionCache {

    private static final String KEY_PREFIX = "auth:token-version:";
    private static final Duration TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redisTemplate;
    private final UserRepository userRepository;

    /**
     * 取用户当前的令牌版本。
     *
     * @return 版本号；返回 {@code -1} 表示用户不存在或已被删除，调用方应视作令牌失效
     */
    public int currentVersion(Long userId) {
        if (userId == null) {
            return -1;
        }
        try {
            String cached = redisTemplate.opsForValue().get(KEY_PREFIX + userId);
            if (cached != null) {
                return Integer.parseInt(cached);
            }
        } catch (RuntimeException e) {
            log.warn("读取令牌版本缓存失败，回源数据库：{}", e.getMessage());
        }

        int version = userRepository.findById(userId).map(User::getTokenVersion).orElse(-1);
        if (version >= 0) {
            try {
                redisTemplate.opsForValue().set(KEY_PREFIX + userId, String.valueOf(version), TTL);
            } catch (RuntimeException e) {
                log.warn("回填令牌版本缓存失败：{}", e.getMessage());
            }
        }
        return version;
    }

    /** 写操作（禁用/改密/改角色/登出全部设备）后必须调用，否则缓存会在 TTL 内继续放行旧令牌。 */
    public void evict(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            redisTemplate.delete(KEY_PREFIX + userId);
        } catch (RuntimeException e) {
            log.warn("清除令牌版本缓存失败：{}", e.getMessage());
        }
    }
}
