package com.daytrace.application.port;

import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.ReportListItem;
import com.daytrace.application.query.ReportSearchQuery;

import java.util.Optional;

/**
 * 举报读模型端口。
 *
 * <p>把它单列成端口，和 {@code DiaryQueryPort} 是同一个理由：
 * CQRS 的读侧不该被写侧仓储接口绑架 —— 读要的是"拼好的视图"，写要的是"完整的聚合"，
 * 两者的最优 SQL 完全不同。
 */
public interface ReportQueryPort {

    PageResult<ReportListItem> search(ReportSearchQuery query);

    Optional<ReportListItem> findById(Long reportId);
}
