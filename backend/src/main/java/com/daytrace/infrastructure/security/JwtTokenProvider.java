package com.daytrace.infrastructure.security;

import com.daytrace.application.dto.TokenPair;
import com.daytrace.application.port.ParsedToken;
import com.daytrace.application.port.TokenIssuer;
import com.daytrace.application.port.TokenPayload;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * JWT 的签发与解析，实现应用层定义的 {@link TokenIssuer} 端口。
 *
 * <p>整个项目里只有这个类 import {@code io.jsonwebtoken}——这是刻意收窄的：
 * 应用层与接口层拿到的都是 {@link ParsedToken}，将来换成不透明令牌时只需要替换本类。
 *
 * <p>令牌里放什么、不放什么同样是有意设计的：
 * <ul>
 *   <li><b>放</b> {@code sub}（用户 id）、{@code roles}、{@code perms}、{@code tv}（令牌版本）、
 *       {@code jti}（唯一 id，登出时进黑名单用）；</li>
 *   <li><b>不放</b>邮箱、昵称等可变的个人信息——令牌一旦签发就无法修改，
 *       用户改了昵称后令牌里还是旧值，前端会显示错乱。</li>
 * </ul>
 *
 * <p>签名算法由 jjwt 按密钥长度自动选择（≥64 字节走 HS512），不写死是为了换更长密钥时不必改代码。
 */
@Component
public class JwtTokenProvider implements TokenIssuer {

    private static final String CLAIM_TYPE = "type";
    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_PERMISSIONS = "perms";
    private static final String CLAIM_TOKEN_VERSION = "tv";

    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    private final JwtProperties properties;
    private final SecretKey signingKey;

    public JwtTokenProvider(JwtProperties properties) {
        this.properties = properties;
        this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 同时签发访问令牌与刷新令牌。
     *
     * <p>两个令牌的 {@code jti} 必须不同，否则登出时把一个 jti 拉黑会连带作废另一个。
     */
    @Override
    public TokenPair issue(TokenPayload payload) {
        Instant now = Instant.now();
        String accessToken = build(payload, TYPE_ACCESS, now, properties.accessExpireSeconds());
        String refreshToken = build(payload, TYPE_REFRESH, now, properties.refreshExpireSeconds());
        return TokenPair.of(accessToken, refreshToken, properties.accessExpireSeconds());
    }

    private String build(TokenPayload payload, String type, Instant now, long ttlSeconds) {
        return Jwts.builder()
                .subject(String.valueOf(payload.userId()))
                .issuer(properties.issuer())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .claim(CLAIM_TYPE, type)
                .claim(CLAIM_USERNAME, payload.username())
                .claim(CLAIM_ROLES, payload.roles() == null ? List.of() : payload.roles())
                .claim(CLAIM_PERMISSIONS, payload.permissions() == null ? List.of() : payload.permissions())
                .claim(CLAIM_TOKEN_VERSION, payload.tokenVersion())
                .signWith(signingKey)
                .compact();
    }

    @Override
    public ParsedToken parse(String token) {
        Claims claims = parseClaims(token);
        return new ParsedToken(
                Long.valueOf(claims.getSubject()),
                claims.get(CLAIM_USERNAME, String.class),
                readStringList(claims, CLAIM_ROLES),
                readStringList(claims, CLAIM_PERMISSIONS),
                readInt(claims, CLAIM_TOKEN_VERSION),
                claims.getId(),
                TYPE_REFRESH.equals(claims.get(CLAIM_TYPE, String.class)),
                remainingSeconds(claims));
    }

    /**
     * 校验签名、签发者、有效期。
     *
     * @throws BusinessException 任何不合法情况统一抛 401，不区分"签名错"还是"格式错"——
     *                           这些信息对攻击者而言都不该给
     */
    private Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(properties.issuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录凭证无效");
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> readStringList(Claims claims, String key) {
        Object value = claims.get(key);
        return value instanceof List<?> list ? (List<String>) list : List.of();
    }

    private static int readInt(Claims claims, String key) {
        Object value = claims.get(key);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static long remainingSeconds(Claims claims) {
        Date expiration = claims.getExpiration();
        if (expiration == null) {
            return 0;
        }
        return Math.max(0, expiration.toInstant().getEpochSecond() - Instant.now().getEpochSecond());
    }
}
