package com.daytrace.infrastructure.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * 基于 Redis 有序集合的滑动窗口限流。
 *
 * <p><b>为什么不用"INCR + EXPIRE"的固定窗口</b>：固定窗口在边界上会放过两倍流量 ——
 * 额度 10 次/分钟时，用户在 12:00:59 打 10 次、12:01:00 再打 10 次，两次都合法，
 * 但这一秒钟内实际承受了 20 次。这是固定窗口的固有缺陷，不是实现 bug。
 * 滑动窗口用"只统计最近 N 秒内的时间戳"把这个洞堵上。
 *
 * <p><b>为什么用 ZSET</b>：集合成员是"这次请求的时间戳 + 随机串"，
 * 既能按分数（时间）裁剪过期成员，又能 O(log N) 拿到窗口内的精确次数。
 * 用 List 也能做，但裁剪只能遍历；用 Hash 则没法按分数范围删。
 *
 * <p><b>为什么每次只在集合里留窗口内的成员</b>：{@code removeRangeByScore} 先裁剪再计数，
 * 所以集合大小天然被窗口内的请求数封顶，不会随时间无限增长。
 *
 * <p><b>失败时放行（fail-open）</b>：Redis 挂掉时按"不限流"处理并打 warn。
 * 限流是保护措施，不是业务规则 —— 因为缓存故障把全站写操作变成 429，
 * 造成的伤害比"短暂失去限流保护"大得多。这个取舍与 {@code TokenBlacklist} 保持一致。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitService {

    private static final String KEY_PREFIX = "daytrace:rate:";

    private final StringRedisTemplate redisTemplate;

    /**
     * 尝试获取一次配额。
     *
     * @param key       逻辑名（即注解上的 {@code key}）
     * @param dimension 维度值，用户 id 或 IP
     * @param limit     窗口内允许次数
     * @param window    窗口长度
     * @return true 放行，false 已超限
     */
    public boolean tryAcquire(String key, String dimension, int limit, Duration window) {
        if (limit <= 0) {
            // limit <= 0 视为"该接口不限流"，便于压测时临时关掉
            return true;
        }
        long now = System.currentTimeMillis();
        long windowMillis = window.toMillis();
        String redisKey = KEY_PREFIX + key + ":" + dimension;
        try {
            ZSetOperations<String, String> zset = redisTemplate.opsForZSet();
            // 先把窗口之外的记录裁掉，剩下的才是"最近 window 内的请求"
            zset.removeRangeByScore(redisKey, 0, now - windowMillis);
            Long count = zset.zCard(redisKey);
            if (count != null && count >= limit) {
                log.debug("触发限流：key={}, dimension={}, count={}, limit={}", key, dimension, count, limit);
                return false;
            }
            // 成员必须唯一：同一毫秒内的两次请求若用时间戳作成员会被 ZSET 合并成一条，额度就白给了
            zset.add(redisKey, now + ":" + UUID.randomUUID(), now);
            // 整个键的过期时间取窗口长度即可：窗口滑过去之后集合本来就是空的
            redisTemplate.expire(redisKey, window);
            return true;
        } catch (RuntimeException e) {
            log.warn("限流检查失败，按放行处理：key={}, {}", key, e.getMessage());
            return true;
        }
    }
}
