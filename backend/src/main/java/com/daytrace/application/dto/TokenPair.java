package com.daytrace.application.dto;

/**
 * 一对令牌。
 *
 * <p>访问令牌短期有效（默认 2 小时）随请求携带；刷新令牌长期有效（默认 7 天）只用于换新，
 * 且每次刷新后作废，降低被窃取后的可利用窗口。
 *
 * @param accessToken  访问令牌
 * @param refreshToken 刷新令牌
 * @param tokenType    固定为 {@code Bearer}，前端拼接 Authorization 头时使用
 * @param expiresIn    访问令牌剩余有效秒数，供前端提前静默刷新
 */
public record TokenPair(String accessToken, String refreshToken, String tokenType, long expiresIn) {

    public static TokenPair of(String accessToken, String refreshToken, long expiresIn) {
        return new TokenPair(accessToken, refreshToken, "Bearer", expiresIn);
    }
}
