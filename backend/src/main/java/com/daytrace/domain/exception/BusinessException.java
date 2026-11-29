package com.daytrace.domain.exception;

import lombok.Getter;

/**
 * 业务异常。
 *
 * <p>领域层与仓储层只抛这一种异常，由 {@code GlobalExceptionHandler} 统一翻译成响应体。
 * 领域层不依赖 Spring，因此这里不继承 {@code ResponseStatusException}。
 *
 * <p>不使用异常的堆栈填充（{@code super(msg, null, false, false)}）：业务异常是预期分支，
 * 每次抛都抓一次堆栈在高并发下是纯浪费，且日志里塞满堆栈反而掩盖真问题。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage(), null, false, false);
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String detail) {
        super(detail == null ? errorCode.getMessage() : detail, null, false, false);
        this.errorCode = errorCode;
    }
}
