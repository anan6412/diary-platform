package com.daytrace.application.query;

import java.time.LocalDateTime;

/**
 * 一条待落库的操作审计记录（写入模型）。
 *
 * <p>由 {@code OperationLogAspect} 在请求线程里组装完成，再交给异步写入器落库。
 * 之所以把字段摊平成一个 record、而不是传整个 {@code ProceedingJoinPoint}：
 * JoinPoint 持有方法引用与参数数组，跨线程传递既危险（线程池复用时会串数据），
 * 也把 AspectJ 的类型泄漏到了应用层。
 *
 * @param userId    操作人主键；未认证请求（如登录失败、注册）为 {@code null}
 * @param username  操作人登录名快照；未认证时尽力从请求体里的 {@code username} 字段补
 * @param module    业务模块
 * @param action    动作描述
 * @param method    HTTP 方法
 * @param uri       请求路径，<b>不含查询串</b>——查询串里可能带令牌
 * @param ip        客户端 IP，优先取 {@code X-Forwarded-For} 首段
 * @param success   业务方法是否正常返回；抛异常即为 {@code false}
 * @param costMs    方法执行耗时（毫秒）
 * @param detail    关键参数摘要，已脱敏并截断到 1000 字符
 * @param createdAt 请求发生时间，在请求线程取，避免异步线程里时间漂移
 */
public record OperationLogEntry(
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
