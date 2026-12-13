package com.daytrace.infrastructure.websocket;

import com.daytrace.application.port.ParsedToken;
import com.daytrace.infrastructure.security.JwtTokenProvider;
import com.daytrace.infrastructure.security.TokenBlacklist;
import com.daytrace.infrastructure.security.TokenVersionCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * WebSocket 握手鉴权：无论令牌合法与否，连接都必须先过这一关。
 *
 * <p><b>为什么不能靠 Spring Security 的过滤器</b>：浏览器的 {@code WebSocket} 构造器
 * <b>不允许自定义请求头</b>，前端没法把 {@code Authorization: Bearer ...} 带上来。
 * 协议层唯一能塞东西的地方是 URL 查询串（或 {@code Sec-WebSocket-Protocol}），
 * 所以令牌从 {@code ?token=} 传，校验也只能在握手阶段自己做。
 *
 * <p><b>所以 {@code /ws/**} 在 {@code SecurityConfig} 里是 permitAll 的</b>——
 * 这是有意为之，不是漏配：HTTP 层放行到握手，真正的拒绝发生在这里。
 * 若在 HTTP 层要求认证，未带头的握手请求会先被 401 掉，WebSocket 根本走不到这一步。
 *
 * <p><b>三道校验与 HTTP 接口保持一致</b>：签名与有效期（{@code JwtTokenProvider}）、
 * 是否已登出（Redis 黑名单）、令牌版本是否被顶掉（改密 / 禁用 / 改角色）。
 * 少任何一道，都会出现"HTTP 接口 401、WebSocket 还活着"的不一致，
 * 攻击者只要不刷新页面就能一直收推送。
 *
 * <p>另外拒绝刷新令牌：它在 HTTP 侧本来就不能访问业务接口，这里没有理由例外。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WsHandshakeInterceptor implements HandshakeInterceptor {

    /** 握手成功后放在会话 attributes 里的用户 id，handler 从这儿取。 */
    static final String ATTR_USER_ID = "daytrace.userId";

    private static final String QUERY_TOKEN = "token";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider tokenProvider;
    private final TokenBlacklist tokenBlacklist;
    private final TokenVersionCache tokenVersionCache;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String token = resolveToken(request);
        if (token == null) {
            return reject(response, "握手缺少令牌");
        }
        ParsedToken parsed;
        try {
            parsed = tokenProvider.parse(token);
        } catch (RuntimeException e) {
            // 解析失败的具体原因（过期 / 签名错）不往客户端吐，与 HTTP 侧的 401 保持同样口径
            return reject(response, "令牌无效：" + e.getMessage());
        }
        if (parsed.refreshToken()) {
            return reject(response, "刷新令牌不能用于建立连接");
        }
        if (tokenBlacklist.isRevoked(parsed.jti())) {
            return reject(response, "令牌已作废");
        }
        int currentVersion = tokenVersionCache.currentVersion(parsed.userId());
        if (currentVersion != parsed.tokenVersion()) {
            return reject(response, "令牌已失效（权限或状态变更）");
        }

        attributes.put(ATTR_USER_ID, parsed.userId());
        log.debug("WebSocket 握手通过：user={}", parsed.userId());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // 握手完成后的清理工作这里没有，留空即可
    }

    /**
     * 令牌来源依次是：查询串 {@code ?token=}（浏览器唯一可行的方式）、
     * {@code Authorization} 头（服务端脚本、压测工具可以用）。
     */
    private static String resolveToken(ServerHttpRequest request) {
        MultiValueMap<String, String> params =
                UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
        String fromQuery = params.getFirst(QUERY_TOKEN);
        if (fromQuery != null && !fromQuery.isBlank()) {
            return fromQuery;
        }
        String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String fromHeader = header.substring(BEARER_PREFIX.length()).trim();
            return fromHeader.isEmpty() ? null : fromHeader;
        }
        return null;
    }

    /**
     * 拒绝握手。
     *
     * <p>返回 false 之后 Spring 会终止升级，但默认不带状态码，客户端只能看到
     * "连接被关闭"，排查时完全不知道是没带 token 还是 token 过期。
     * 这里显式写 401，让 {@code onerror} 里至少能看到原因。
     */
    private static boolean reject(ServerHttpResponse response, String reason) {
        log.debug("WebSocket 握手被拒：{}", reason);
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }
}
