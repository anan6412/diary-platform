package com.daytrace.infrastructure.websocket;

import com.daytrace.application.dto.NotificationVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 推送实现测试。
 *
 * <p>重点不是"能不能发出去"（那是注册表的事），而是<b>协议格式</b>与
 * <b>不该发的时候不发</b>。前者错了前端要改解析、后者错了要么白占线程，
 * 要么在用户离线时刷一屏错误日志。
 */
class WebSocketNotificationPusherTest {

    private static final long ALICE = 4L;

    private WsSessionRegistry registry;
    private ObjectMapper objectMapper;
    private WebSocketNotificationPusher pusher;

    @BeforeEach
    void setUp() {
        registry = mock(WsSessionRegistry.class);
        objectMapper = new ObjectMapper().findAndRegisterModules();
        pusher = new WebSocketNotificationPusher(registry, objectMapper);
    }

    private NotificationVO notification() {
        return new NotificationVO(99L, "DIARY_APPROVED", "日记通过",
                "你的日记已通过审核", "审核意见：内容健康，通过",
                "/diaries/3", "DIARY", 3L, false, LocalDateTime.of(2026, 12, 13, 19, 0));
    }

    @Test
    @DisplayName("在线的用户：推出去的消息带 event 信封，前端能按事件类型分流")
    void pushesWithEnvelope() {
        when(registry.sessionCount(ALICE)).thenReturn(1);

        pusher.push(ALICE, notification());

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(registry).pushToUser(eq(ALICE), payload.capture());
        String json = payload.getValue();
        assertTrue(json.contains("\"event\":\"notification\""), json);
        assertTrue(json.contains("\"data\""), json);
        assertTrue(json.contains("你的日记已通过审核"), json);
        // 前端要知道点进去跳哪，链接必须带上
        assertTrue(json.contains("/diaries/3"), json);
    }

    @Test
    @DisplayName("用户不在线：直接返回，不去打扰注册表")
    void skipsWhenOffline() {
        when(registry.sessionCount(ALICE)).thenReturn(0);

        pusher.push(ALICE, notification());

        verify(registry, never()).pushToUser(anyLong(), any());
    }

    @Test
    @DisplayName("参数为空时静默返回，不抛空指针")
    void ignoresNullArguments() {
        assertDoesNotThrow(() -> pusher.push(null, notification()));
        assertDoesNotThrow(() -> pusher.push(ALICE, null));
        verify(registry, never()).pushToUser(anyLong(), any());
    }

    @Test
    @DisplayName("序列化失败只记日志：推送是额外动作，不能反噬已落库的通知")
    void swallowsSerializationFailure() throws Exception {
        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.writeValueAsString(any()))
                .thenThrow(mock(com.fasterxml.jackson.core.JsonProcessingException.class));
        when(registry.sessionCount(ALICE)).thenReturn(1);
        WebSocketNotificationPusher failing = new WebSocketNotificationPusher(registry, broken);

        assertDoesNotThrow(() -> failing.push(ALICE, notification()));
        verify(registry, never()).pushToUser(anyLong(), any());
    }
}
