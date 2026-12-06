package com.daytrace.application.query;

import java.time.LocalDateTime;

/**
 * 审计日志列表项（读出模型）。
 *
 * <p>字段与 {@code sys_operation_log} 一一对应，不做裁剪：审计页的用途就是"看全"，
 * 少一列就可能看不出问题。{@code detail} 已在写入时脱敏，读出无需二次处理。
 *
 * @param id        主键
 * @param userId    操作人主键，未认证为 {@code null}
 * @param username  操作人快照
 * @param module    业务模块
 * @param action    动作描述
 * @param method    HTTP 方法
 * @param uri       请求路径
 * @param ip        客户端 IP
 * @param success   是否成功
 * @param costMs    耗时（毫秒）
 * @param detail    参数摘要（已脱敏）
 * @param createdAt 发生时间
 */
public record OperationLogItem(
        Long id,
        Long userId,
        String username,
        String module,
        String action,
        String method,
        String uri,
        String ip,
        boolean success,
        int costMs,
        String detail,
        LocalDateTime createdAt
) {
}
