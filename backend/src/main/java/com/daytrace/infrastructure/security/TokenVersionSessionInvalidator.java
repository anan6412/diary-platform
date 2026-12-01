package com.daytrace.infrastructure.security;

import com.daytrace.application.port.SessionInvalidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 会话失效端口的实现：清掉 Redis 里的令牌版本缓存。
 *
 * <p>数据库里的 {@code token_version} 已经由聚合根递增并落库，这里只负责让缓存失效，
 * 使下一次请求立刻读到新版本号。Redis 不可用时不抛异常——版本号本身仍在数据库里，
 * 最坏情况是延迟 TTL（5 分钟）后生效，而"抛异常"会让管理员的一次禁用操作直接失败。
 */
@Component
@RequiredArgsConstructor
public class TokenVersionSessionInvalidator implements SessionInvalidator {

    private final TokenVersionCache tokenVersionCache;

    @Override
    public void invalidateAll(Long userId) {
        tokenVersionCache.evict(userId);
    }
}
