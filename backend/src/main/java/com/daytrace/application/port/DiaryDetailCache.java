package com.daytrace.application.port;

import com.daytrace.application.query.DiaryDetail;

import java.util.Optional;

/**
 * 日记详情缓存端口。
 *
 * <p><b>缓存的是什么</b>：{@link DiaryDetail} 这个读模型，而不是 HTTP 响应。
 * 响应里含 {@code allowedActions} 这类"因人而异"的字段，缓存整份响应会出现
 * "作者看到审核按钮、审核员看到编辑按钮"的串味；读模型是同一个东西，
 * 权限判断在取出来之后照旧走一遍，缓存对鉴权完全透明。
 *
 * <p><b>为什么需要这个端口</b>：应用层不能直接依赖 Redis 实现，否则
 * "换缓存 / 关缓存 / 写测试时用内存实现"都要改应用服务。
 *
 * <p><b>三条约定</b>（实现方必须遵守）：
 * <ol>
 *   <li>取不到、解析失败、Redis 故障，一律返回 {@link Optional#empty()}，
 *       由调用方回源数据库 —— 缓存永远不能成为"读不到"的理由；</li>
 *   <li>只缓存完整对象，不做部分字段缓存，避免"半新半旧"的读模型；</li>
 *   <li>{@link #evict(Long)} 必须幂等且容忍 Redis 故障。</li>
 * </ol>
 */
public interface DiaryDetailCache {

    /** 取缓存；未命中返回空。 */
    Optional<DiaryDetail> get(Long diaryId);

    /** 写入缓存，TTL 由实现决定。 */
    void put(DiaryDetail detail);

    /**
     * 让某篇日记的缓存失效。
     *
     * <p>任何写操作（编辑、删除、提交、撤回、审核、下架）之后都必须调用。
     * 漏掉一处就会出现"已经下架但详情页还是旧内容"——
     * 而这类陈旧数据会直接变成内容安全问题。
     */
    void evict(Long diaryId);
}
