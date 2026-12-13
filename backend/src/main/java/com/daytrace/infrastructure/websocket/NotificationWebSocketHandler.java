package com.daytrace.infrastructure.websocket;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * 站内通知的 WebSocket 端点（{@code /ws/notify}）。
 *
 * <p>只做三件事：连上就登记、断开就摘除、收到 {@code ping} 回 {@code pong}。
 * <b>没有"订阅"消息</b>：推送目标由握手时的令牌决定，客户端发什么都不能改变
 * 自己收到谁的通知。把这些能力做成协议消息，等于给自己开了一个"能否收别人的通知"
 * 的越权面，而收益为零 —— 同一时刻一个用户只会收到属于自己的通知。
 *
 * <p>心跳是必要的：中间的 nginx、负载均衡、运营商 NAT 都会在几十秒到几分钟内
 * 掐掉"长时间无数据"的连接，而客户端往往察觉不到（TCP 半开）。
 * 由服务端应答 {@code pong}，前端就能靠"多久没收到 pong"判断连接是否已经假死。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    /** 前端发这个字符串来测活；回同样的短帧，不浪费带宽也不需要 JSON 解析。 */
    private static final String PING = "ping";
    private static final String PONG = "pong";
    private static final int MAX_TEXT_LENGTH = 1024;

    private final WsSessionRegistry sessionRegistry;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = userIdOf(session);
        if (userId == null) {
            // 正常流程下握手拦截器已经保证了 userId 存在；走到这里说明拦截器被绕过，
            // 此时直接关闭比放一个匿名连接进来安全
            closeQuietly(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        sessionRegistry.register(userId, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        // 不做任何业务解析，长度上限只是为了防止有人往里灌大段数据把内存吃光
        if (payload == null || payload.length() > MAX_TEXT_LENGTH) {
            closeQuietly(session, CloseStatus.TOO_BIG_TO_PROCESS);
            return;
        }
        if (PING.equals(payload.trim())) {
            sessionRegistry.sendToSession(session.getId(), PONG);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("WebSocket 传输异常，准备关闭：session={}，{}", session.getId(), exception.getMessage());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessionRegistry.unregister(userIdOf(session), session.getId());
    }

    private static Long userIdOf(WebSocketSession session) {
        Object value = session.getAttributes().get(WsHandshakeInterceptor.ATTR_USER_ID);
        return value instanceof Long id ? id : null;
    }

    private void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (Exception e) {
            log.debug("关闭 WebSocket 失败（忽略）：session={}", session.getId());
        }
    }
}
