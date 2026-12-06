package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Report;
import com.daytrace.domain.model.ReportStatus;
import com.daytrace.domain.repository.ReportRepository;
import com.daytrace.infrastructure.persistence.mapper.ReportMapper;
import com.daytrace.infrastructure.persistence.po.ReportPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 举报仓储的 MyBatis-Plus 实现。
 *
 * <p>转换只做状态字符串与枚举的互转，不做业务判断 —— 与 {@code DiaryRepositoryImpl} 同一原则。
 */
@Repository
@RequiredArgsConstructor
public class ReportRepositoryImpl implements ReportRepository {

    private final ReportMapper reportMapper;

    @Override
    public Optional<Report> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(reportMapper.selectById(id)).map(ReportRepositoryImpl::toDomain);
    }

    @Override
    public Report save(Report report) {
        return report.getId() == null ? insert(report) : update(report);
    }

    private Report insert(Report report) {
        ReportPO po = new ReportPO();
        po.setDiaryId(report.getDiaryId());
        po.setReporterId(report.getReporterId());
        po.setReason(report.getReason());
        po.setStatus(report.getStatus().name());
        reportMapper.insert(po);
        return toDomain(po);
    }

    /**
     * 更新用显式 {@code set}：处理说明、处理时间、处理人本来就可以是 null
     * （待处理时都是空），用 {@code updateById} 会因为跳过 null 而写不进去。
     */
    private Report update(Report report) {
        reportMapper.update(null, Wrappers.<ReportPO>lambdaUpdate()
                .eq(ReportPO::getId, report.getId())
                .set(ReportPO::getStatus, report.getStatus().name())
                .set(ReportPO::getHandledBy, report.getHandledBy())
                .set(ReportPO::getHandleRemark, report.getHandleRemark())
                .set(ReportPO::getHandledAt, report.getHandledAt()));
        return report;
    }

    @Override
    public boolean existsByDiaryAndReporter(Long diaryId, Long reporterId) {
        Long count = reportMapper.selectCount(Wrappers.<ReportPO>lambdaQuery()
                .eq(ReportPO::getDiaryId, diaryId)
                .eq(ReportPO::getReporterId, reporterId));
        return count != null && count > 0;
    }

    @Override
    public long countPendingByDiary(Long diaryId) {
        Long count = reportMapper.selectCount(Wrappers.<ReportPO>lambdaQuery()
                .eq(ReportPO::getDiaryId, diaryId)
                .eq(ReportPO::getStatus, ReportStatus.PENDING.name()));
        return count == null ? 0L : count;
    }

    private static Report toDomain(ReportPO po) {
        return Report.restore(
                po.getId(),
                po.getDiaryId(),
                po.getReporterId(),
                po.getReason(),
                ReportStatus.of(po.getStatus()),
                po.getHandledBy(),
                po.getHandleRemark(),
                po.getHandledAt(),
                po.getCreatedAt(),
                po.getUpdatedAt());
    }
}
