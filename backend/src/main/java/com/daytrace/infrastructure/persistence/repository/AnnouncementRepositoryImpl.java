package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Announcement;
import com.daytrace.domain.model.AnnouncementStatus;
import com.daytrace.domain.repository.AnnouncementRepository;
import com.daytrace.infrastructure.persistence.mapper.AnnouncementMapper;
import com.daytrace.infrastructure.persistence.po.AnnouncementPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 公告仓储的 MyBatis-Plus 实现。
 *
 * <p>只做领域对象与 PO 的转换，不放业务判断 —— 与 {@code ReportRepositoryImpl} 同一原则。
 *
 * <p>更新用显式 {@code set}：置顶位从 1 改回 0 时，{@code updateById} 会跳过 null
 * 但这里传的是 0 而非 null，其实二者都行；仍选择显式 set，
 * 是为了让"更新哪几列"在代码里一眼可见，以后加字段不会误写进发布人等不可变列。
 */
@Repository
@RequiredArgsConstructor
public class AnnouncementRepositoryImpl implements AnnouncementRepository {

    private final AnnouncementMapper announcementMapper;

    @Override
    public Optional<Announcement> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(announcementMapper.selectById(id)).map(AnnouncementRepositoryImpl::toDomain);
    }

    @Override
    public Announcement save(Announcement announcement) {
        return announcement.getId() == null ? insert(announcement) : update(announcement);
    }

    private Announcement insert(Announcement announcement) {
        AnnouncementPO po = new AnnouncementPO();
        po.setTitle(announcement.getTitle());
        po.setContent(announcement.getContent());
        po.setPublisherId(announcement.getPublisherId());
        po.setStatus(announcement.getStatus().getValue());
        po.setPinned(toInt(announcement.isPinned()));
        announcementMapper.insert(po);
        return toDomain(po);
    }

    private Announcement update(Announcement announcement) {
        announcementMapper.update(null, Wrappers.<AnnouncementPO>lambdaUpdate()
                .eq(AnnouncementPO::getId, announcement.getId())
                .set(AnnouncementPO::getTitle, announcement.getTitle())
                .set(AnnouncementPO::getContent, announcement.getContent())
                .set(AnnouncementPO::getStatus, announcement.getStatus().getValue())
                .set(AnnouncementPO::getPinned, toInt(announcement.isPinned())));
        return announcement;
    }

    @Override
    public void deleteById(Long id) {
        if (id != null) {
            // @TableLogic：这里实际执行 UPDATE deleted = 1，记录仍在库里可追溯
            announcementMapper.deleteById(id);
        }
    }

    private static Announcement toDomain(AnnouncementPO po) {
        return Announcement.restore(
                po.getId(),
                po.getTitle(),
                po.getContent(),
                po.getPublisherId(),
                AnnouncementStatus.of(po.getStatus()),
                Integer.valueOf(1).equals(po.getPinned()),
                po.getCreatedAt(),
                po.getUpdatedAt());
    }

    private static Integer toInt(boolean value) {
        return value ? 1 : 0;
    }
}
