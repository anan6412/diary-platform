package com.daytrace.infrastructure.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 限流核心逻辑测试。
 *
 * <p>限流这种东西最容易"看起来在工作"：注解加上了、日志也打了，
 * 但额度算错、窗口没裁、Redis 挂了直接 429 —— 三种都只在线上才暴露。
 * 所以这里把三类判定钉死：额度内放行、额度外拒绝、异常时放行。
 */
class RateLimitServiceTest {

    private StringRedisTemplate redisTemplate;
    private ZSetOperations<String, String> zset;
    private RateLimitService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        zset = mock(ZSetOperations.class);
        when(redisTemplate.opsForZSet()).thenReturn(zset);
        service = new RateLimitService(redisTemplate);
    }

    @Test
    @DisplayName("窗口内没到额度：放行并记一次")
    void allowsWithinLimit() {
        when(zset.zCard(anyString())).thenReturn(3L);

        assertTrue(service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1)));

        verify(zset).add(anyString(), anyString(), anyDouble());
        verify(redisTemplate).expire(anyString(), eq(Duration.ofDays(1)));
    }

    @Test
    @DisplayName("刚好处在额度上：拒绝，且不再写入记录")
    void rejectsAtLimit() {
        when(zset.zCard(anyString())).thenReturn(20L);

        assertFalse(service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1)));

        verify(zset, never()).add(anyString(), anyString(), anyDouble());
    }

    @Test
    @DisplayName("超过额度：拒绝")
    void rejectsOverLimit() {
        when(zset.zCard(anyString())).thenReturn(99L);

        assertFalse(service.tryAcquire("auth:login", "ip:1.2.3.4", 10, Duration.ofMinutes(1)));
    }

    @Test
    @DisplayName("计数前先裁掉窗口外的记录，否则额度会被永久占满")
    void trimsBeforeCounting() {
        when(zset.zCard(anyString())).thenReturn(0L);

        service.tryAcquire("auth:login", "ip:1.2.3.4", 10, Duration.ofMinutes(1));

        verify(zset).removeRangeByScore(anyString(), eq(0d), anyDouble());
    }

    @Test
    @DisplayName("不同维度用不同的键，一个用户被限不影响别人")
    void dimensionIsolatesKeys() {
        when(zset.zCard("daytrace:rate:diary:create:user:1")).thenReturn(20L);
        when(zset.zCard("daytrace:rate:diary:create:user:2")).thenReturn(0L);

        assertFalse(service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1)));
        assertTrue(service.tryAcquire("diary:create", "user:2", 20, Duration.ofDays(1)));
    }

    @Test
    @DisplayName("limit 为 0 表示不限流，直接放行且不碰 Redis")
    void zeroLimitDisablesLimiting() {
        assertTrue(service.tryAcquire("any", "user:1", 0, Duration.ofMinutes(1)));

        verify(redisTemplate, never()).opsForZSet();
    }

    @Test
    @DisplayName("Redis 不可用时放行（fail-open）：缓存故障不该让全站写不了")
    void failsOpenWhenRedisIsDown() {
        when(redisTemplate.opsForZSet()).thenThrow(new IllegalStateException("redis down"));

        assertTrue(service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1)));
    }

    @Test
    @DisplayName("写入后设置过期时间，避免键永久堆积")
    void setsExpiry() {
        when(zset.zCard(anyString())).thenReturn(0L);

        service.tryAcquire("report:create", "user:7", 10, Duration.ofHours(24));

        verify(redisTemplate).expire(anyString(), eq(Duration.ofHours(24)));
    }

    @Test
    @DisplayName("同一毫秒的两次请求用的是不同成员，不会被 ZSET 合并掉一次额度")
    void membersAreUniqueEvenInSameMillisecond() {
        when(zset.zCard(anyString())).thenReturn(0L);

        service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1));
        service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1));

        org.mockito.ArgumentCaptor<String> members =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(zset, org.mockito.Mockito.times(2)).add(anyString(), members.capture(), anyDouble());
        assertFalse(members.getAllValues().get(0).equals(members.getAllValues().get(1)));
    }

    @Test
    @DisplayName("zCard 返回 null（键刚被裁剪掉）按 0 处理")
    void nullCardTreatedAsZero() {
        when(zset.zCard(anyString())).thenReturn(null);

        assertTrue(service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1)));
    }

    @Test
    @DisplayName("异常发生在 add 之后也不影响放行结果")
    void addFailureStillAllows() {
        when(zset.zCard(anyString())).thenReturn(0L);
        when(zset.add(anyString(), anyString(), anyDouble())).thenThrow(new IllegalStateException("oom"));
        // add 抛异常会被外层的 catch 捕获，整体仍按放行处理
        assertTrue(service.tryAcquire("diary:create", "user:1", 20, Duration.ofDays(1)));
    }
}
