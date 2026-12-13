package com.daytrace.infrastructure.cache;

import com.daytrace.application.query.DiaryDetail;
import com.daytrace.domain.model.Tag;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 日记详情缓存测试。
 *
 * <p>缓存最危险的两个失败模式这里各钉一条：
 * <ul>
 *   <li><b>读出来是脏的</b>：JSON 解析失败若不处理，每次请求都抛异常 → 详情页整体不可用；</li>
 *   <li><b>该失效的没失效</b>：写了但没删，用户看到旧内容，而这是内容安全问题，不是性能问题。</li>
 * </ul>
 * 另外显式覆盖"Redis 故障"：缓存层任何异常都必须降级为未命中，绝不能把异常抛给业务。
 */
class RedisDiaryDetailCacheTest {

    private static final Long DIARY_ID = 10L;

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private RedisDiaryDetailCache cache;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        cache = new RedisDiaryDetailCache(redisTemplate, new ObjectMapper().findAndRegisterModules());
    }

    private DiaryDetail detail() {
        return new DiaryDetail(DIARY_ID, 4L, "今天的雨", "正文内容", null, null,
                "PUBLISHED", true, LocalDate.of(2026, 12, 13), 12,
                List.of(new Tag(1L, "随笔", "#378ADD", 3L)),
                LocalDateTime.of(2026, 12, 13, 10, 0), LocalDateTime.of(2026, 12, 13, 9, 0),
                LocalDateTime.of(2026, 12, 13, 10, 0));
    }

    @Test
    @DisplayName("命中：JSON 能原样还原成读模型（含标签列表与日期类型）")
    void roundTripWorks() throws Exception {
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(detail());
        when(valueOps.get("diary:detail:10")).thenReturn(json);

        Optional<DiaryDetail> cached = cache.get(DIARY_ID);

        assertTrue(cached.isPresent());
        assertEquals("今天的雨", cached.get().title());
        assertEquals(1, cached.get().tags().size());
        assertEquals("随笔", cached.get().tags().get(0).name());
        // LocalDate / LocalDateTime 必须真的还原成时间类型，而不是字符串
        assertEquals(LocalDate.of(2026, 12, 13), cached.get().diaryDate());
    }

    @Test
    @DisplayName("未命中返回空，由调用方回源")
    void missReturnsEmpty() {
        when(valueOps.get(anyString())).thenReturn(null);

        assertFalse(cache.get(DIARY_ID).isPresent());
    }

    @Test
    @DisplayName("写缓存带 TTL，且键是 diary:detail:{id}")
    void putUsesTtlAndKey() throws Exception {
        cache.put(detail());

        verify(valueOps).set(eq("diary:detail:10"), anyString(), eq(Duration.ofMinutes(2)));
    }

    @Test
    @DisplayName("没有主键的对象不写入（新建尚未落库时 id 为空）")
    void putSkipsNullId() {
        DiaryDetail unsaved = new DiaryDetail(null, 4L, "t", "c", null, null, "DRAFT", false,
                LocalDate.now(), 1, List.of(), null, LocalDateTime.now(), LocalDateTime.now());

        cache.put(unsaved);

        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("缓存里是坏 JSON：按未命中处理并删掉这个键，否则每次读都失败")
    void malformedJsonIsEvicted() {
        when(valueOps.get("diary:detail:10")).thenReturn("{not json");

        assertFalse(cache.get(DIARY_ID).isPresent());
        verify(redisTemplate).delete("diary:detail:10");
    }

    @Test
    @DisplayName("Redis 读故障：降级为未命中，不抛异常")
    void redisReadFailureDegrades() {
        when(valueOps.get(anyString())).thenThrow(new IllegalStateException("connection refused"));

        assertFalse(cache.get(DIARY_ID).isPresent());
    }

    @Test
    @DisplayName("Redis 写故障：只记日志，不影响业务返回")
    void redisWriteFailureSwallowed() {
        org.mockito.Mockito.doThrow(new IllegalStateException("down"))
                .when(valueOps).set(anyString(), anyString(), any(Duration.class));

        cache.put(detail());
        // 没有异常抛出即通过
    }

    @Test
    @DisplayName("失效一个存在的键")
    void evictDeletesKey() {
        cache.evict(DIARY_ID);

        verify(redisTemplate).delete("diary:detail:10");
    }

    @Test
    @DisplayName("失效时 Redis 故障也不外抛")
    void evictFailureSwallowed() {
        when(redisTemplate.delete(anyString())).thenThrow(new IllegalStateException("down"));

        cache.evict(DIARY_ID);
        // 没有异常抛出即通过
    }

    @Test
    @DisplayName("空 id 什么都不做")
    void nullIdIsIgnored() {
        assertFalse(cache.get(null).isPresent());
        cache.evict(null);
        cache.put(null);

        verify(redisTemplate, never()).delete(anyString());
    }
}
