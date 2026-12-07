package com.daytrace.application.port;

import com.daytrace.application.query.AnnouncementListItem;
import com.daytrace.application.query.AnnouncementSearchQuery;
import com.daytrace.application.query.PageResult;

import java.util.Optional;

/**
 * 公告读模型端口。
 *
 * <p>与 {@code ReportQueryPort} 同构：读侧要的是"拼好昵称的视图行"，
 * 写侧要的是"完整聚合"，两者的最优 SQL 不同，因此分开。
 */
public interface AnnouncementQueryPort {

    PageResult<AnnouncementListItem> search(AnnouncementSearchQuery query);

    Optional<AnnouncementListItem> findById(Long id);
}
