package com.daytrace.application.port;

import com.daytrace.application.query.CommentListItem;
import com.daytrace.application.query.CommentSearchQuery;
import com.daytrace.application.query.PageResult;

import java.util.Optional;

/**
 * 评论读模型端口。
 *
 * <p>与 {@code ReportQueryPort} 同一个理由：CQRS 的读侧要的是"拼好昵称、算好权限的视图"，
 * 写侧要的是"完整的聚合"，两者的最优 SQL 完全不同，不该塞进一个仓储接口里。
 */
public interface CommentQueryPort {

    PageResult<CommentListItem> search(CommentSearchQuery query);

    Optional<CommentListItem> findById(Long commentId, Long viewerId);
}
