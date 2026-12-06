package com.daytrace.application.service;

import com.daytrace.application.port.OperationLogQueryPort;
import com.daytrace.application.query.OperationLogItem;
import com.daytrace.application.query.OperationLogQuery;
import com.daytrace.application.query.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 操作审计日志查询服务。
 *
 * <p>这一层目前只是对端口的转发，看起来"多余"，但它承担两个职责：
 * <ol>
 *   <li>让 Controller 只依赖应用服务，不直接碰端口 —— 端口是实现细节，
 *       换存储（比如将来接 ELK）时不用改接口层；</li>
 *   <li>事务边界放在这里：查询是只读事务，驱动可以做只读优化，
 *       也防止以后加了"读日志时顺便写点什么"忘了加事务。</li>
 * </ol>
 *
 * <p>审计日志<b>没有写接口</b>。写入只发生在切面里，且不可人工修改或删除：
 * 可编辑的审计日志等于没有审计。
 */
@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final OperationLogQueryPort operationLogQueryPort;

    @Transactional(readOnly = true)
    public PageResult<OperationLogItem> search(OperationLogQuery query) {
        return operationLogQueryPort.search(query);
    }

    @Transactional(readOnly = true)
    public List<String> modules() {
        return operationLogQueryPort.distinctModules();
    }
}
