package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.application.port.OperationLogQueryPort;
import com.daytrace.application.query.OperationLogItem;
import com.daytrace.application.query.OperationLogQuery;
import com.daytrace.application.query.PageResult;
import com.daytrace.infrastructure.persistence.mapper.OperationLogMapper;
import com.daytrace.infrastructure.persistence.po.OperationLogPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Objects;

/**
 * 审计日志读取实现。
 *
 * <p>排序固定为 {@code created_at DESC, id DESC}：同一秒内可能有多条，
 * 只按时间排会出现"刷新一次顺序就变"的抖动。加上自增主键作为第二排序键，
 * 结果才稳定可翻页。
 *
 * <p>索引配合：{@code idx_oplog_user_created (user_id, created_at)} 让"按人查 + 按时间倒序"
 * 走覆盖范围扫描；{@code idx_oplog_module (module, created_at)} 同理服务模块筛选。
 * 两个条件同时传时 MySQL 只能选一个索引，另一个退化为回表过滤——数据量不大时无妨，
 * 真要优化得上组合索引，这里不做过度设计。
 */
@Repository
@RequiredArgsConstructor
public class OperationLogQueryAdapter implements OperationLogQueryPort {

    private final OperationLogMapper operationLogMapper;

    @Override
    public PageResult<OperationLogItem> search(OperationLogQuery query) {
        QueryWrapper<OperationLogPO> wrapper = Wrappers.query();

        if (query.module() != null) {
            wrapper.eq("module", query.module());
        }
        if (query.userId() != null) {
            wrapper.eq("user_id", query.userId());
        }
        if (query.success() != null) {
            wrapper.eq("success", query.success() ? 1 : 0);
        }
        if (query.keyword() != null) {
            String keyword = query.keyword();
            wrapper.and(w -> w.like("uri", keyword)
                    .or().like("action", keyword)
                    .or().like("username", keyword));
        }
        if (query.from() != null) {
            wrapper.ge("created_at", query.from());
        }
        if (query.to() != null) {
            wrapper.le("created_at", query.to());
        }
        wrapper.orderByDesc("created_at").orderByDesc("id");

        Page<OperationLogPO> page = operationLogMapper.selectPage(
                new Page<>(query.page(), query.size()), wrapper);

        List<OperationLogItem> items = page.getRecords().stream()
                .map(OperationLogQueryAdapter::toItem)
                .toList();
        return PageResult.of(items, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public List<String> distinctModules() {
        List<Object> values = operationLogMapper.selectObjs(
                Wrappers.<OperationLogPO>query().select("DISTINCT module").orderByAsc("module"));
        return values.stream()
                .filter(Objects::nonNull)
                .map(Object::toString)
                .filter(module -> !module.isBlank())
                .toList();
    }

    private static OperationLogItem toItem(OperationLogPO po) {
        return new OperationLogItem(
                po.getId(),
                po.getUserId(),
                po.getUsername(),
                po.getModule(),
                po.getAction(),
                po.getMethod(),
                po.getUri(),
                po.getIp(),
                po.getSuccess() != null && po.getSuccess() == 1,
                po.getCostMs() == null ? 0 : po.getCostMs(),
                po.getDetail(),
                po.getCreatedAt());
    }
}
