package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.DiaryAction;
import com.daytrace.domain.model.DiaryAuditRecord;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.repository.DiaryAuditRepository;
import com.daytrace.infrastructure.persistence.mapper.DiaryAuditRecordMapper;
import com.daytrace.infrastructure.persistence.po.DiaryAuditRecordPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 审核流水仓储实现。
 *
 * <p>{@code createdAt} 不在这里赋值，交给数据库的 {@code DEFAULT CURRENT_TIMESTAMP}：
 * 应用服务器时间可能不一致，一条流水的时间用哪个时钟要以数据库为准，
 * 否则多实例部署时会出现"后发生的事排在前面"。
 */
@Repository
@RequiredArgsConstructor
public class DiaryAuditRepositoryImpl implements DiaryAuditRepository {

    private final DiaryAuditRecordMapper auditMapper;

    @Override
    public void append(DiaryAuditRecord record) {
        DiaryAuditRecordPO po = new DiaryAuditRecordPO();
        po.setDiaryId(record.diaryId());
        po.setFromStatus(record.fromStatus().name());
        po.setToStatus(record.toStatus().name());
        po.setAction(record.action().getCode());
        po.setOperatorId(record.operatorId());
        po.setOperatorRole(record.operatorRole());
        po.setRemark(record.remark());
        auditMapper.insert(po);
    }

    @Override
    public List<DiaryAuditRecord> findByDiaryId(Long diaryId) {
        return auditMapper.selectList(Wrappers.<DiaryAuditRecordPO>lambdaQuery()
                        .eq(DiaryAuditRecordPO::getDiaryId, diaryId)
                        .orderByAsc(DiaryAuditRecordPO::getCreatedAt)
                        .orderByAsc(DiaryAuditRecordPO::getId))
                .stream()
                .map(DiaryAuditRepositoryImpl::toDomain)
                .toList();
    }

    private static DiaryAuditRecord toDomain(DiaryAuditRecordPO po) {
        return new DiaryAuditRecord(
                po.getId(),
                po.getDiaryId(),
                DiaryStatus.of(po.getFromStatus()),
                DiaryStatus.of(po.getToStatus()),
                actionOf(po.getAction()),
                po.getOperatorId(),
                po.getOperatorRole(),
                po.getRemark(),
                po.getCreatedAt());
    }

    private static DiaryAction actionOf(String code) {
        for (DiaryAction action : DiaryAction.values()) {
            if (action.getCode().equalsIgnoreCase(code)) {
                return action;
            }
        }
        throw new IllegalArgumentException("未知的审核动作：" + code);
    }
}
