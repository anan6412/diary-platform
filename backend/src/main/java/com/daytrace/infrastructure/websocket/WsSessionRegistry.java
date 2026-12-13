package com.daytrace.infrastructure.websocket;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线连接注册表：谁在线、一个用户开了几个页面、往哪几个连接发消息。
 *
 * <p><b>为什么需要这一层</b>：{@code WebSocketHandler} 是单例，Spring 对同一个 handler
 * 的每次连接都只交给你一个 {@code WebSocketSession}，它不会替你维护"用户 → 连接"的索引。
 * 而没有这个索引，事件监听器拿到的是 {@code userId}，它根本不知道该往哪个 socket 写。
 *
 * <p><b>一个用户多连接</b>：同一个人可能在两个浏览器标签页、一台电脑一个手机上同时开着。
 * 所以值是"会话集合"而不是单个会话；任何一处关闭只摘掉自己那一项，
 * 集合空了才把整个用户从表里删掉（否则 Map 会随用户数无限增长）。
 *
 * <p><b>为什么要 {@link ConcurrentWebSocketSessionDecorator}</b>：
 * 推送来自事件线程，同一个会话上可能出现并发 {@code sendMessage}，
 * 而原生 {@code WebSocketSession} 并不保证线程安全，并发写会直接把帧写坏
 * （表现为客户端收到乱码或连接被对端断开）。这个装饰器把发送串行化，
 * 并在缓冲超限时主动断开连接，避免一个卡死的客户端拖垮内存。
 *
 * <p><b>关闭的会话要主动摘掉</b>：客户端断网时容器不一定立刻回调
 * {@code afterConnectionClosed}，所以推送时顺手检查 {@code isOpen()}，
 * 发现已关闭就地清理 —— 这是"懒清理"，比开一个定时扫描线程便宜得多。
 */
@Slf4j
@Component
public class WsSessionRegistry {

    /** 单条消息发送的最长等待时间，超时即关闭该连接，防止慢客户端拖住推送线程。 */
    private static final int SEND_TIME_LIMIT_MS = 5_000;

    /** 允许积压的未发送数据上限；超过说明客户端已经跟不上，断开比无限缓冲更安全。 */
    private static final int BUFFER_SIZE_LIMIT = 512 * 1024;

    /** userId → (sessionId → 已包装的会话)。 */
    private final Map<Long, Map<String, WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();

    /**
     * 登记一条新连接。
     *
     * @param userId 握手阶段解析出的用户 id
     * @param raw    容器交给 handler 的原始会话
     * @return 包装后的会话，调用方后续的回复也应通过它发送
     */
    public WebSocketSession register(Long userId, WebSocketSession raw) {
        WebSocketSession session = new ConcurrentWebSocketSessionDecorator(
                raw, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
        sessionsByUser.computeIfAbsent(userId, key -> new ConcurrentHashMap<>())
                .put(raw.getId(), session);
        log.debug("WebSocket 已连接：user={}, session={}, 当前该用户 {} 条连接",
                userId, raw.getId(), sessionCount(userId));
        return session;
    }

    /**
     * 摘除一条连接。用户不在表里、会话 id 对不上都不会抛异常 ——
     * 关闭回调重复触发是常态，这里必须幂等。
     */
    public void unregister(Long userId, String sessionId) {
        if (userId == null || sessionId == null) {
            return;
        }
        Map<String, WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null) {
            return;
        }
        sessions.remove(sessionId);
        if (sessions.isEmpty()) {
            // 只在集合确实空了才删用户，否则会把同一个人刚新建的另一条连接一起丢掉
            sessionsByUser.remove(userId, sessions);
        }
        log.debug("WebSocket 已断开：user={}, session={}", userId, sessionId);
    }

    /**
     * 把消息推给某个用户的全部在线连接。
     *
     * @return 实际发出成功的连接数；0 表示用户当前不在线（这是正常情况，不是错误）
     */
    public int pushToUser(Long userId, String payload) {
        if (userId == null || payload == null) {
            return 0;
        }
        Map<String, WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return 0;
        }
        TextMessage message = new TextMessage(payload);
        int delivered = 0;
        for (Map.Entry<String, WebSocketSession> entry : sessions.entrySet()) {
            WebSocketSession session = entry.getValue();
            if (!session.isOpen()) {
                sessions.remove(entry.getKey(), session);
                continue;
            }
            if (sendQuietly(session, message)) {
                delivered++;
            }
        }
        if (sessions.isEmpty()) {
            sessionsByUser.remove(userId, sessions);
        }
        return delivered;
    }

    /** 给单条连接回消息（心跳应答用）。 */
    public boolean sendToSession(String sessionId, String payload) {
        WebSocketSession target = findSession(sessionId);
        return target != null && sendQuietly(target, new TextMessage(payload));
    }

    /** 某个用户当前的连接数。 */
    public int sessionCount(Long userId) {
        Map<String, WebSocketSession> sessions = sessionsByUser.get(userId);
        return sessions == null ? 0 : sessions.size();
    }

    /** 当前在线用户数（去重后），供监控与看板使用。 */
    public int onlineUserCount() {
        return sessionsByUser.size();
    }

    private WebSocketSession findSession(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        for (Map<String, WebSocketSession> sessions : sessionsByUser.values()) {
            WebSocketSession session = sessions.get(sessionId);
            if (session != null) {
                return session;
            }
        }
        return null;
    }

    /**
     * 发送失败只记日志：单条连接出问题不能影响同用户的其他连接，
     * 更不能把异常抛回调用方（调用方在事务提交后的事件线程里）。
     */
    private boolean sendQuietly(WebSocketSession session, TextMessage message) {
        try {
            session.sendMessage(message);
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("WebSocket 推送失败，session={}：{}", session.getId(), e.getMessage());
            return false;
        }
    }
}
