package com.daytrace.infrastructure.security;

import com.daytrace.application.dto.TokenPair;
import com.daytrace.application.port.ParsedToken;
import com.daytrace.application.port.TokenPayload;
import com.daytrace.domain.exception.BusinessException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 令牌签发与解析测试。
 *
 * <p>重点不在"能签能解"，而在**该拒绝的都被拒绝**：篡改、过期、别的系统用同一密钥签的令牌。
 * 这几条才是安全问题真正会出问题的地方。
 */
class JwtTokenProviderTest {

    private static final String SECRET = "unit-test-secret-key-0123456789-abcdefghijklmnopqrstuvwxyz";
    private static final String ISSUER = "diary-platform-test";

    private final JwtProperties properties = new JwtProperties(SECRET, 120, 7, ISSUER);
    private final JwtTokenProvider provider = new JwtTokenProvider(properties);

    private static TokenPayload samplePayload() {
        return new TokenPayload(42L, "alice",
                List.of("REVIEWER"),
                List.of("diary:audit", "diary:read:all"),
                3);
    }

    private static SecretKey signingKey() {
        return Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("签发：返回一对互不相同的令牌，类型为 Bearer")
    void issue_should_return_distinct_token_pair() {
        TokenPair pair = provider.issue(samplePayload());

        assertNotEquals(pair.accessToken(), pair.refreshToken());
        assertEquals("Bearer", pair.tokenType());
        assertEquals(properties.accessExpireSeconds(), pair.expiresIn());
        assertEquals(3, pair.accessToken().split("\\.").length);
    }

    @Test
    @DisplayName("签发：访问令牌与刷新令牌的 jti 必须不同")
    void issue_should_use_different_jti() {
        TokenPair pair = provider.issue(samplePayload());
        ParsedToken access = provider.parse(pair.accessToken());
        ParsedToken refresh = provider.parse(pair.refreshToken());

        assertNotEquals(access.jti(), refresh.jti());
    }

    @Test
    @DisplayName("解析：完整还原载荷")
    void parse_should_restore_payload() {
        TokenPair pair = provider.issue(samplePayload());
        ParsedToken parsed = provider.parse(pair.accessToken());

        assertEquals(42L, parsed.userId());
        assertEquals("alice", parsed.username());
        assertEquals(List.of("REVIEWER"), parsed.roles());
        assertEquals(List.of("diary:audit", "diary:read:all"), parsed.permissions());
        assertEquals(3, parsed.tokenVersion());
        assertFalse(parsed.refreshToken());
        assertTrue(parsed.remainingSeconds() > 7000);
    }

    @Test
    @DisplayName("解析：刷新令牌的标记为 true，不能当访问令牌用")
    void parse_should_mark_refresh_token() {
        TokenPair pair = provider.issue(samplePayload());
        assertTrue(provider.parse(pair.refreshToken()).refreshToken());
    }

    @Test
    @DisplayName("拒绝：签名被篡改")
    void parse_should_reject_tampered_signature() {
        TokenPair pair = provider.issue(samplePayload());
        String token = pair.accessToken();
        String tampered = token.substring(0, token.length() - 4) + "AAAA";

        assertThrows(BusinessException.class, () -> provider.parse(tampered));
    }

    @Test
    @DisplayName("拒绝：已过期的令牌")
    void parse_should_reject_expired_token() {
        String expired = Jwts.builder()
                .subject("42")
                .issuer(ISSUER)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(3600)))
                .signWith(signingKey())
                .compact();

        assertThrows(BusinessException.class, () -> provider.parse(expired));
    }

    @Test
    @DisplayName("拒绝：签发者不匹配（同密钥的其他系统令牌）")
    void parse_should_reject_foreign_issuer() {
        String foreign = Jwts.builder()
                .subject("42")
                .issuer("another-system")
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey())
                .compact();

        assertThrows(BusinessException.class, () -> provider.parse(foreign));
    }

    @Test
    @DisplayName("拒绝：空串与非法格式")
    void parse_should_reject_malformed_input() {
        assertThrows(BusinessException.class, () -> provider.parse(""));
        assertThrows(BusinessException.class, () -> provider.parse("not-a-token"));
        assertThrows(BusinessException.class, () -> provider.parse("a.b.c"));
    }
}
