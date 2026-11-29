package com.daytrace.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;

/**
 * JWT 配置项，绑定 {@code daytrace.jwt.*}。
 *
 * <p>用 record + 紧凑构造器做启动期校验：密钥长度不足 32 字节时 {@code hmacShaKeyFor} 会抛
 * {@code WeakKeyException}，但报错信息是"key byte array is not long enough"，
 * 部署时看到这句根本不知道是哪里的问题。在这里提前拦住，并直接说明怎么修。
 *
 * @param secret              HS256 签名密钥，至少 32 字节，生产环境必须由环境变量注入
 * @param accessExpireMinutes 访问令牌有效期（分钟）
 * @param refreshExpireDays   刷新令牌有效期（天）
 * @param issuer              签发者，解析时会强制校验，防止别的系统的同密钥 Token 串进来
 */
@ConfigurationProperties(prefix = "daytrace.jwt")
public record JwtProperties(
        String secret,
        long accessExpireMinutes,
        long refreshExpireDays,
        String issuer
) {

    private static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT 密钥长度不足：HS256 要求至少 " + MIN_SECRET_BYTES + " 字节，当前为 "
                            + (secret == null ? 0 : secret.getBytes(StandardCharsets.UTF_8).length)
                            + "。请通过 JWT_SECRET 环境变量注入一个足够长的随机串。");
        }
        if (accessExpireMinutes <= 0) {
            accessExpireMinutes = 120;
        }
        if (refreshExpireDays <= 0) {
            refreshExpireDays = 7;
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "diary-platform";
        }
    }

    public long accessExpireSeconds() {
        return accessExpireMinutes * 60;
    }

    public long refreshExpireSeconds() {
        return refreshExpireDays * 24 * 60 * 60;
    }
}
