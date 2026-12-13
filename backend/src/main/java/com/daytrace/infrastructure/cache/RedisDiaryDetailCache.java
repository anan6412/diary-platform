package com.daytrace.infrastructure.cache;

import com.daytrace.application.port.DiaryDetailCache;
import com.daytrace.application.query.DiaryDetail;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * 日记详情缓存的 Redis 实现（JSON 序列化）。
 *
 * <p><b>TTL 定 2 分钟，不是随便定的</b>：写操作会主动失效，TTL 只是"漏了某条失效路径"时的
 * 兜底。定长了，一次漏删就是几分钟的错误内容；定太短（几秒），缓存命中率接近于零，
 * 白付一次序列化开销。2 分钟与"详情页的读多写少"这个特征匹配：一篇已发布日记
 * 在几分钟内被读几十次、改一次，是典型形态。
 *
 * <p><b>为什么键里不带用户 id</b>：缓存的是读模型而不是响应，可见性判断在服务层
 * 取出来之后照旧执行。若按用户分片，同一篇热门日记会被缓存 N 份，
 * 命中率反而下降，失效还要扫全部用户的键。
 *
 * <p><b>故障一律降级为未命中</b>：Redis 挂掉时读请求全部回源数据库。
 * 这是刻意的取舍 —— 缓存故障应该表现为"变慢"，而不是"打不开"。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisDiaryDetailCache implements DiaryDetailCache {

    private static final String KEY_PREFIX = "diary:detail:";
    private static final Duration TTL = Duration.ofMinutes(2);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public Optional<DiaryDetail> get(Long diaryId) {
        if (diaryId == null) {
            return Optional.empty();
        }
        String key = KEY_PREFIX + diaryId;
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, DiaryDetail.class));
        } catch (Exception e) {
            // 解析失败通常是类结构改过了、缓存里还是老格式：删掉这个键，避免每次读都解析失败
            log.warn("读取日记缓存失败，按未命中处理并清除该键：diaryId={}, {}", diaryId, e.getMessage());
            evict(diaryId);
            return Optional.empty();
        }
    }

    @Override
    public void put(DiaryDetail detail) {
        if (detail == null || detail.id() == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(detail);
            redisTemplate.opsForValue().set(KEY_PREFIX + detail.id(), json, TTL);
        } catch (Exception e) {
            // 写缓存失败不影响任何业务流程，只是这一次白算了
            log.warn("写入日记缓存失败：diaryId={}, {}", detail.id(), e.getMessage());
        }
    }

    @Override
    public void evict(Long diaryId) {
        if (diaryId == null) {
            return;
        }
        try {
            redisTemplate.delete(KEY_PREFIX + diaryId);
        } catch (RuntimeException e) {
            log.warn("清除日记缓存失败：diaryId={}, {}", diaryId, e.getMessage());
        }
    }
}
