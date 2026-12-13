package com.daytrace.infrastructure.websocket;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket 端点注册。
 *
 * <p>用原生 {@code WebSocketHandler} 而不是 STOMP：本项目只有"服务端单向推送通知"
 * 一个场景，STOMP 带来的订阅、消息代理、{@code /topic} 目的地全用不上，
 * 反而要多引 {@code spring-messaging} 与一套心跳协议，答辩时还得解释"为什么需要 broker"。
 * 原生 handler 一行依赖都不用加（{@code spring-boot-starter-websocket} 已在 pom 里）。
 *
 * <p><b>关于跨域</b>：{@code setAllowedOriginPatterns} 只放行本机端口。
 * 浏览器发起 WebSocket 时同样受同源策略约束，但 WebSocket 请求不受 CORS 预检保护，
 * 若不在这里显式限制，任意站点都能用受害者的令牌建立连接（CSWSH 攻击）。
 * 要求令牌放在 URL 里已经提高了门槛（攻击者拿不到令牌就建不了连），
 * 但白名单仍应保留 —— 上线时收敛为具体域名。
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    /** 通知推送端点。 */
    public static final String ENDPOINT_NOTIFY = "/ws/notify";

    private final NotificationWebSocketHandler notificationHandler;
    private final WsHandshakeInterceptor handshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(notificationHandler, ENDPOINT_NOTIFY)
                .addInterceptors(handshakeInterceptor)
                .setAllowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*");
    }
}
