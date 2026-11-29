package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 统一响应体。
 *
 * <p>约定：{@code code == 200} 表示成功，其余取值见 {@code ErrorCode}。
 * 前端只判断 {@code code}，HTTP 状态行同时也保持语义一致（便于用浏览器/网关排查）。
 *
 * @param <T> 业务数据类型
 */
@Schema(description = "统一响应体")
public record R<T>(
        @Schema(description = "业务码，200 表示成功", example = "200")
        int code,
        @Schema(description = "提示信息", example = "OK")
        String message,
        @Schema(description = "业务数据")
        T data,
        @Schema(description = "服务端响应时间")
        LocalDateTime timestamp
) {

    public static <T> R<T> ok(T data) {
        return new R<>(200, "OK", data, LocalDateTime.now());
    }

    public static R<Void> ok() {
        return new R<>(200, "OK", null, LocalDateTime.now());
    }

    public static <T> R<T> fail(int code, String message) {
        return new R<>(code, message, null, LocalDateTime.now());
    }
}
