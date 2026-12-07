package com.daytrace.domain.repository;

import com.daytrace.domain.model.Announcement;

import java.util.Optional;

/**
 * 公告写侧仓储。
 *
 * <p>只声明领域需要的三种写操作：查一条、存一条、删一条。
 * 列表与详情这类"拼好直接给前端"的读操作走 {@code AnnouncementQueryPort}，
 * 与 {@code ReportRepository} 保持同一套 CQRS 切分。
 *
 * <p>{@code deleteById} 在基础设施层落地为 MyBatis-Plus 逻辑删除，
 * 也就是 {@code UPDATE announcement SET deleted = 1}，
 * 而不是物理删除 —— 公告的发布痕迹需要保留，误删也能从库里恢复。
 */
public interface AnnouncementRepository {

    Optional<Announcement> findById(Long id);

    Announcement save(Announcement announcement);

    void deleteById(Long id);
}
