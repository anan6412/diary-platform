package com.daytrace.application.port;

import com.daytrace.application.query.OperationLogItem;
import com.daytrace.application.query.OperationLogQuery;
import com.daytrace.application.query.PageResult;

import java.util.List;

/**
 * 操作审计日志读取端口。
 *
 * <p>审计日志没有领域行为（不能改、不能删），因此不建聚合根与仓储接口，
 * 直接暴露一个只读查询端口，避免为了"分层完整"造出一个空壳实体。
 */
public interface OperationLogQueryPort {

    /**
     * 分页查询，按发生时间倒序（最新的在最前）。
     */
    PageResult<OperationLogItem> search(OperationLogQuery query);

    /**
     * 出现过的模块名（去重、按名称排序），供管理端渲染筛选下拉。
     */
    List<String> distinctModules();
}
