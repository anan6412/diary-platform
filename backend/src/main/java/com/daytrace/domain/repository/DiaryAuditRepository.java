package com.daytrace.domain.repository;

import com.daytrace.domain.model.DiaryAuditRecord;

import java.util.List;

/**
 * 审核流水仓储。
 *
 * <p>接口只有"追加"和"按日记查"，没有更新与删除 —— 流水在语义上就是不可变的。
 * 不提供这两个方法，比提供了再靠规范约束更可靠。
 */
public interface DiaryAuditRepository {

    void append(DiaryAuditRecord record);

    /** 按时间正序返回，前端直接从上到下渲染成时间线。 */
    List<DiaryAuditRecord> findByDiaryId(Long diaryId);
}
