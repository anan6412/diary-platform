package com.daytrace.infrastructure.websocket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 在线连接注册表测试。
 *
 * <p>这个类是整个推送链路的"地址簿"：它一旦把会话记错、或者该摘的没摘，
 * 表现会是"用户 A 收到用户 B 的通知"或者"连接越开越多直到 OOM"——
 * 两种都不会有异常，只会在运行几小时后才被发现。所以这里逐条钉住这些语义。
 */
class WsSessionRegistryTest {

    private static final long ALICE = 4L;
    private static final long BOB = 5L;

    private WsSessionRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new WsSessionRegistry();
    }

    private WebSocketSession openSession(String sessionId) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(sessionId);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    @Test
    @DisplayName("登记后能查到，在线用户数按人去重")
    void registerTracksOnlineUsers() {
        registry.register(ALICE, openSession("a-1"));
        registry.register(ALICE, openSession("a-2"));
        registry.register(BOB, openSession("b-1"));

        assertEquals(2, registry.sessionCount(ALICE));
        assertEquals(1, registry.sessionCount(BOB));
        // 三个连接但只有两个人 —— 看板要的是人数，不是连接数
        assertEquals(2, registry.onlineUserCount());
    }

    @Test
    @DisplayName("推送给某人的全部连接，不会串到别人那里")
    void pushGoesToAllSessionsOfThatUserOnly() throws Exception {
        WebSocketSession alice1 = openSession("a-1");
        WebSocketSession alice2 = openSession("a-2");
        WebSocketSession bob1 = openSession("b-1");
        registry.register(ALICE, alice1);
        registry.register(ALICE, alice2);
        registry.register(BOB, bob1);

        int delivered = registry.pushToUser(ALICE, "{\"event\":\"notification\"}");

        assertEquals(2, delivered);
        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(alice1).sendMessage(captor.capture());
        verify(alice2).sendMessage(captor.capture());
        verify(bob1, never()).sendMessage(any());
        assertEquals("{\"event\":\"notification\"}", captor.getValue().getPayload());
    }

    @Test
    @DisplayName("用户不在线时推送返回 0，不抛异常")
    void pushToOfflineUserIsNoop() {
        assertEquals(0, registry.pushToUser(ALICE, "{}"));
        assertEquals(0, registry.sessionCount(ALICE));
    }

    @Test
    @DisplayName("同一用户关掉一个页面不影响另一个页面")
    void unregisterOneKeepsTheOther() {
        registry.register(ALICE, openSession("a-1"));
        registry.register(ALICE, openSession("a-2"));

        registry.unregister(ALICE, "a-1");

        assertEquals(1, registry.sessionCount(ALICE));
        assertEquals(1, registry.onlineUserCount());
    }

    @Test
    @DisplayName("全部连接关掉后用户从表里消失，不在线用户数归零")
    void unregisterLastSessionRemovesUser() {
        registry.register(ALICE, openSession("a-1"));

        registry.unregister(ALICE, "a-1");

        assertEquals(0, registry.sessionCount(ALICE));
        assertEquals(0, registry.onlineUserCount());
    }

    @Test
    @DisplayName("重复关闭回调是幂等的，不会把别人的连接一起删掉")
    void unregisterIsIdempotent() {
        registry.register(ALICE, openSession("a-1"));
        registry.register(BOB, openSession("b-1"));

        registry.unregister(ALICE, "a-1");
        registry.unregister(ALICE, "a-1");
        registry.unregister(null, null);

        assertEquals(1, registry.onlineUserCount());
        assertEquals(1, registry.sessionCount(BOB));
    }

    @Test
    @DisplayName("已关闭的连接在推送时顺手摘掉，不算一次投递")
    void closedSessionIsPrunedOnPush() throws Exception {
        WebSocketSession closed = mock(WebSocketSession.class);
        when(closed.getId()).thenReturn("a-dead");
        when(closed.isOpen()).thenReturn(false);
        registry.register(ALICE, closed);

        int delivered = registry.pushToUser(ALICE, "{}");

        assertEquals(0, delivered);
        verify(closed, never()).sendMessage(any());
        // 懒清理：这次推送把它摘掉了，用户也随之从在线表里消失
        assertEquals(0, registry.onlineUserCount());
    }

    @Test
    @DisplayName("单个连接发送失败不影响同一用户的其他连接")
    void sendFailureDoesNotBreakOthers() throws Exception {
        WebSocketSession broken = openSession("a-broken");
        WebSocketSession healthy = openSession("a-ok");
        doThrow(new java.io.IOException("broken pipe")).when(broken).sendMessage(any());
        registry.register(ALICE, broken);
        registry.register(ALICE, healthy);

        int delivered = registry.pushToUser(ALICE, "{}");

        assertEquals(1, delivered);
        verify(healthy, times(1)).sendMessage(any());
    }

    @Test
    @DisplayName("回单条连接的消息（心跳应答）只发给那一条")
    void sendToSessionTargetsOnlyThatSession() throws Exception {
        WebSocketSession alice1 = openSession("a-1");
        WebSocketSession alice2 = openSession("a-2");
        registry.register(ALICE, alice1);
        registry.register(ALICE, alice2);

        assertTrue(registry.sendToSession("a-1", "pong"));

        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(alice1).sendMessage(captor.capture());
        verify(alice2, never()).sendMessage(any());
        assertEquals("pong", captor.getValue().getPayload());
    }

    @Test
    @DisplayName("给不存在的会话发消息返回 false")
    void sendToUnknownSessionReturnsFalse() {
        assertFalse(registry.sendToSession("nope", "pong"));
        assertFalse(registry.sendToSession(null, "pong"));
    }

    @Test
    @DisplayName("空参数不写入表：避免 userId 为 null 的键污染在线统计")
    void ignoresBlankArguments() {
        assertEquals(0, registry.pushToUser(null, "{}"));
        assertEquals(0, registry.pushToUser(ALICE, null));
        assertEquals(0, registry.onlineUserCount());
    }

    @Test
    @DisplayName("register 返回的是可并发安全发送的包装会话")
    void registerReturnsDecoratedSession() throws Exception {
        WebSocketSession raw = openSession("a-1");

        WebSocketSession decorated = registry.register(ALICE, raw);
        decorated.sendMessage(new TextMessage("hello"));

        verify(raw).sendMessage(any());
        assertEquals("a-1", decorated.getId());
    }
}
