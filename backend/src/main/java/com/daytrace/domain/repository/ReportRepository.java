package com.daytrace.domain.repository;

import com.daytrace.domain.model.Report;

import java.util.Optional;

/**
 * 举报单的写侧仓储。
 *
 * <p>列表查询走应用层读模型端口（{@code ReportQueryPort}）：举报列表要带日记标题、
 * 举报人昵称、处理人昵称，那是三张表的事，没必要先把举报还原成聚合再逐条补名字。
 */
public interface ReportRepository {

    Optional<Report> findById(Long id);

    /** 新建或更新，返回带主键的聚合。 */
    Report save(Report report);

    /**
     * 是否已举报过。
     *
     * <p>应用层用它给出友好的 409 提示；数据库唯一索引 {@code uk_report_diary_reporter}
     * 才是并发下的最终防线 —— 两个请求同时通过这一层检查时，只有一条能落库。
     */
    boolean existsByDiaryAndReporter(Long diaryId, Long reporterId);

    /** 某篇日记还有多少条待处理举报，审核台据此显示"1 篇内容被 3 人举报"。 */
    long countPendingByDiary(Long diaryId);
}
