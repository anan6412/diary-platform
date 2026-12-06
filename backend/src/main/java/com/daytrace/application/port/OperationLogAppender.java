package com.daytrace.application.port;

import com.daytrace.application.query.OperationLogEntry;

/**
 * 操作审计日志写入端口。
 *
 * <p>应用层只声明"要留一笔"，不关心落到 MySQL 还是文件。实现必须是
 * <b>尽力而为（best-effort）</b>：写日志失败只允许告警，绝不能反向打断业务请求。
 *
 * @see com.daytrace.infrastructure.persistence.repository.OperationLogAppenderImpl
 */
public interface OperationLogAppender {

    /**
     * 追加一条审计记录。实现方应保证本方法快速返回（异步落库），且不抛异常。
     *
     * @param entry 已组装完成的记录
     */
    void append(OperationLogEntry entry);
}
