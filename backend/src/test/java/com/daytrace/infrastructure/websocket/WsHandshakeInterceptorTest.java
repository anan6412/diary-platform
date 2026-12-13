package com.daytrace.infrastructure.websocket;

import com.daytrace.application.port.TokenPayload;
import com.daytrace.infrastructure.security.JwtProperties;
import com.daytrace.infrastructure.security.JwtTokenProvider;
import com.daytrace.infrastructure.security.TokenBlacklist;
import com.daytrace.infrastructure.security.TokenVersionCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * WebSocket 握手鉴权测试。
 *
 * <p>这一层比普通接口的鉴权更容易出漏洞，因为：
 * <ul>
 *   <li>浏览器不能给 WebSocket 带 {@code Authorization} 头，令牌只能走查询串，</li>
 *   <li>HTTP 层为此把 {@code /ws/**} 放行了 —— 也就是说，<b>这里是唯一一道门</b>。</li>
 * </ul>
 * 这里少校验一项，就会出现"HTTP 401 但 WebSocket 还能收推送"的不一致，
 * 而且没有任何接口测试会发现它。
 */
class WsHandshakeInterceptorTest {

    private static final long USER_ID = 4L;
    private static final String SECRET = "daytrace-test-secret-key-must-be-long-enough-0123456789";
    private static final String ISSUER = "diary-platform";

    private JwtTokenProvider tokenProvider;
    private TokenBlacklist tokenBlacklist;
    private TokenVersionCache tokenVersionCache;
    private WsHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        tokenProvider = new JwtTokenProvider(new JwtProperties(SECRET, 120, 7, ISSUER));
        tokenBlacklist = mock(TokenBlacklist.class);
        tokenVersionCache = mock(TokenVersionCache.class);
        when(tokenVersionCache.currentVersion(USER_ID)).thenReturn(0);
        interceptor = new WsHandshakeInterceptor(tokenProvider, tokenBlacklist, tokenVersionCache);
    }

    private String accessToken() {
        return tokenProvider.issue(new TokenPayload(USER_ID, "alice", List.of("USER"),
                List.of("diary:read:own"), 0)).accessToken();
    }

    private ServerHttpRequest request(String query) {
        MockHttpServletRequest raw = new MockHttpServletRequest("GET", "/ws/notify");
        if (query != null) {
            raw.setQueryString(query);
        }
        return new ServletServerHttpRequest(raw);
    }

    private ServerHttpResponse response() {
        return new ServletServerHttpResponse(new MockHttpServletResponse());
    }

    private boolean handshake(String query, Map<String, Object> attributes) {
        return interceptor.beforeHandshake(request(query), response(), null, attributes);
    }

    @Test
    @DisplayName("合法访问令牌：放行并把 userId 交给 handler")
    void acceptsValidToken() {
        Map<String, Object> attributes = new HashMap<>();

        assertTrue(handshake("token=" + accessToken(), attributes));
        assertEquals(USER_ID, attributes.get(WsHandshakeInterceptor.ATTR_USER_ID));
    }

    @Test
    @DisplayName("没带令牌：拒绝并回 401")
    void rejectsMissingToken() {
        Map<String, Object> attributes = new HashMap<>();
        MockHttpServletResponse raw = new MockHttpServletResponse();
        ServerHttpResponse response = new ServletServerHttpResponse(raw);

        assertFalse(interceptor.beforeHandshake(request(null), response, null, attributes));
        assertEquals(HttpStatus.UNAUTHORIZED.value(), raw.getStatus());
        assertTrue(attributes.isEmpty());
    }

    @Test
    @DisplayName("令牌格式错：拒绝")
    void rejectsGarbageToken() {
        assertFalse(handshake("token=not-a-jwt", new HashMap<>()));
    }

    @Test
    @DisplayName("刷新令牌不能用来建连接，否则「短期访问令牌」的意义就没了")
    void rejectsRefreshToken() {
        String refresh = tokenProvider.issue(new TokenPayload(USER_ID, "alice", List.of("USER"),
                List.of(), 0)).refreshToken();

        assertFalse(handshake("token=" + refresh, new HashMap<>()));
    }

    @Test
    @DisplayName("已登出的令牌：拒绝（与 HTTP 接口口径一致）")
    void rejectsRevokedToken() {
        String token = accessToken();
        when(tokenBlacklist.isRevoked(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);

        assertFalse(handshake("token=" + token, new HashMap<>()));
    }

    @Test
    @DisplayName("令牌版本落后（改密/禁用/改角色后）：拒绝，不能靠不刷新页面继续收推送")
    void rejectsStaleTokenVersion() {
        String token = accessToken();
        when(tokenVersionCache.currentVersion(USER_ID)).thenReturn(1);

        assertFalse(handshake("token=" + token, new HashMap<>()));
    }

    @Test
    @DisplayName("用户已删除（版本返回 -1）：拒绝")
    void rejectsDeletedUser() {
        String token = accessToken();
        when(tokenVersionCache.currentVersion(USER_ID)).thenReturn(-1);

        assertFalse(handshake("token=" + token, new HashMap<>()));
    }

    @Test
    @DisplayName("服务端脚本可以走 Authorization 头，不必把令牌拼进 URL")
    void acceptsAuthorizationHeader() {
        MockHttpServletRequest raw = new MockHttpServletRequest("GET", "/ws/notify");
        raw.addHeader("Authorization", "Bearer " + accessToken());
        Map<String, Object> attributes = new HashMap<>();

        assertTrue(interceptor.beforeHandshake(new ServletServerHttpRequest(raw), response(), null, attributes));
        assertEquals(USER_ID, attributes.get(WsHandshakeInterceptor.ATTR_USER_ID));
    }
}
