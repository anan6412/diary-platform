package com.daytrace.infrastructure.websocket;

import com.daytrace.application.dto.NotificationVO;
import com.daytrace.application.port.NotificationPusher;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 用 WebSocket 实现 {@link NotificationPusher} 端口。
 *
 * <p>消息格式刻意做成一个带信封的 JSON，而不是裸的 {@code NotificationVO}：
 * <pre>
 * { "event": "notification", "data": { ...NotificationVO... } }
 * </pre>
 * 因为一条连接上将来可能推不止一种东西（撤回、系统公告、强制下线），
 * 前端需要靠 {@code event} 分流。现在就留出这个字段，比到时候改协议、
 * 让已经跑起来的客户端全部不兼容要便宜得多。
 *
 * <p>{@code event} 用常量而非枚举，是因为它属于传输协议（前端约定），
 * 不是领域概念；放进 domain 会让领域层为前端的字段名负责。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketNotificationPusher implements NotificationPusher {

    static final String EVENT_NOTIFICATION = "notification";

    private final WsSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    @Override
    public void push(Long userId, NotificationVO notification) {
        if (userId == null || notification == null) {
            return;
        }
        // 不在线是常态（用户关了页面），直接返回，不需要日应日志刷屏
        if (sessionRegistry.sessionCount(userId) == 0) {
            return;
        }
        String payload;
        try {
            payload = objectMapper.writeValueAsString(new Envelope(EVENT_NOTIFICATION, notification));
        } catch (JsonProcessingException e) {
            // 序列化失败说明 VO 结构有问题，这属于编码缺陷，必须能从日志里看出来
            log.error("通知序列化失败，userId={}, notificationId={}", userId, notification.id(), e);
            return;
        }
        int delivered = sessionRegistry.pushToUser(userId, payload);
        log.debug("通知已推送：userId={}, notificationId={}, 连接数={}",
                userId, notification.id(), delivered);
    }

    /**
     * 推送信封。
     *
     * @param event 事件名，供前端分流
     * @param data  业务负载
     */
    record Envelope(String event, Object data) {
    }
}
