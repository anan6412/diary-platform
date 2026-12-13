package com.daytrace.infrastructure.notification;

import com.daytrace.application.dto.NotificationVO;
import com.daytrace.application.event.DiaryStatusChangedEvent;
import com.daytrace.application.event.ReportHandledEvent;
import com.daytrace.application.port.NotificationPusher;
import com.daytrace.domain.model.DiaryAction;
import com.daytrace.domain.model.DiaryStatus;
import com.daytrace.domain.model.Notification;
import com.daytrace.domain.model.NotificationType;
import com.daytrace.domain.repository.NotificationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通知监听器测试。
 *
 * <p>这个类没有单元测试就会有一个很难发现的问题：事件发了、监听器没订阅上、
 * 通知一条都不产生，而所有接口测试都还是绿的 —— 因为它本来就"没有通知"。
 * 所以这里逐条覆盖"什么事件该发什么通知、什么事件不该发"。
 */
@ExtendWith(MockitoExtension.class)
class NotificationEventListenerTest {

    private static final long AUTHOR = 4L;
    private static final long REVIEWER = 2L;

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationPusher notificationPusher;

    @InjectMocks
    private NotificationEventListener listener;

    private Notification captureSaved() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        return captor.getValue();
    }

    @Nested
    @DisplayName("日记状态变更")
    class DiaryStatusChanged {

        @Test
        @DisplayName("审核通过 -> 通知作者，跳转指向那篇日记")
        void approved() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.PUBLISHED,
                    DiaryAction.APPROVE, REVIEWER, "内容健康，通过"));

            Notification n = captureSaved();
            assertEquals(AUTHOR, n.getUserId());
            assertEquals(NotificationType.DIARY_APPROVED, n.getType());
            assertEquals("你的日记已通过审核", n.getTitle());
            assertEquals("审核意见：内容健康，通过", n.getContent());
            assertEquals("/diaries/3", n.getLink());
            assertEquals("DIARY", n.getBizType());
            assertEquals(3L, n.getBizId());
            assertFalse(n.isRead());
        }

        @Test
        @DisplayName("驳回 -> 正文必须带上驳回理由，否则作者不知道改什么")
        void rejected() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    5L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.REJECTED,
                    DiaryAction.REJECT, REVIEWER, "措辞不当，不适合公开展示"));

            Notification n = captureSaved();
            assertEquals(NotificationType.DIARY_REJECTED, n.getType());
            assertEquals("你的日记未通过审核", n.getTitle());
            assertTrue(n.getContent().contains("措辞不当"));
        }

        @Test
        @DisplayName("下架 -> 用下架类型，而不是笼统的「状态有更新」")
        void takenDown() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    10L, AUTHOR, DiaryStatus.PUBLISHED, DiaryStatus.TAKEN_DOWN,
                    DiaryAction.TAKEDOWN, REVIEWER, "涉及具体公司信息"));

            assertEquals(NotificationType.DIARY_TAKEN_DOWN, captureSaved().getType());
        }

        @Test
        @DisplayName("提交审核不通知作者：他自己点的，发了只会训练用户忽略通知")
        void submitDoesNotNotify() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.DRAFT, DiaryStatus.PENDING,
                    DiaryAction.SUBMIT, AUTHOR, null));

            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("撤回也不通知")
        void withdrawDoesNotNotify() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.DRAFT,
                    DiaryAction.WITHDRAW, AUTHOR, null));

            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("操作人就是作者本人时不通知自己")
        void selfActionSkipped() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PUBLISHED, DiaryStatus.TAKEN_DOWN,
                    DiaryAction.TAKEDOWN, AUTHOR, "自测"));

            verify(notificationRepository, never()).save(any());
        }

        @Test
        @DisplayName("通过但没写审核意见时给一句默认文案，不留空白正文")
        void approvedWithoutRemark() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.PUBLISHED,
                    DiaryAction.APPROVE, REVIEWER, null));

            assertEquals("内容符合公开规范，已进入社区", captureSaved().getContent());
        }
    }

    @Nested
    @DisplayName("举报处理")
    class ReportHandled {

        @Test
        @DisplayName("成立且联动下架 -> 正文补一句「相关内容已下架」")
        void acceptedWithTakedown() {
            listener.onReportHandled(new ReportHandledEvent(
                    8L, 9L, 5L, "ACCEPTED", REVIEWER, "举报成立", true));

            Notification n = captureSaved();
            assertEquals(5L, n.getUserId());
            assertEquals(NotificationType.REPORT_ACCEPTED, n.getType());
            assertEquals("你的举报已成立", n.getTitle());
            assertEquals("处理说明：举报成立；相关内容已下架", n.getContent());
            assertEquals("/diaries/9", n.getLink());
            assertEquals("REPORT", n.getBizType());
            assertEquals(8L, n.getBizId());
        }

        @Test
        @DisplayName("成立但日记已不是公开状态 -> 不谎报「已下架」")
        void acceptedWithoutTakedown() {
            listener.onReportHandled(new ReportHandledEvent(
                    8L, 9L, 5L, "ACCEPTED", REVIEWER, "举报成立", false));

            assertEquals("处理说明：举报成立", captureSaved().getContent());
        }

        @Test
        @DisplayName("驳回 -> 驳回类型")
        void rejected() {
            listener.onReportHandled(new ReportHandledEvent(
                    2L, 7L, 4L, "REJECTED", REVIEWER, "核实后内容正常", false));

            Notification n = captureSaved();
            assertEquals(NotificationType.REPORT_REJECTED, n.getType());
            assertEquals("你的举报未成立", n.getTitle());
        }

        @Test
        @DisplayName("没写处理说明时正文留空而不是「处理说明：null」")
        void noRemarkContentNull() {
            listener.onReportHandled(new ReportHandledEvent(
                    2L, 7L, 4L, "REJECTED", REVIEWER, null, false));

            assertNull(captureSaved().getContent());
        }
    }

    @Nested
    @DisplayName("失败隔离")
    class FailureIsolation {

        @Test
        @DisplayName("仓储抛异常不往外冒：审核已经成功，不能因为通知失败变 500")
        void saveFailureSwallowed() {
            when(notificationRepository.save(any())).thenThrow(new IllegalStateException("db down"));

            assertDoesNotThrow(() -> listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.PUBLISHED,
                    DiaryAction.APPROVE, REVIEWER, "通过")));
        }

        @Test
        @DisplayName("推送抛异常不往外冒：通知已落库，连接好坏与审核结论无关")
        void pushFailureSwallowed() {
            when(notificationRepository.save(any())).thenReturn(savedNotification());
            doThrow(new IllegalStateException("socket closed"))
                    .when(notificationPusher).push(any(), any());

            assertDoesNotThrow(() -> listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.PUBLISHED,
                    DiaryAction.APPROVE, REVIEWER, "通过")));

            // 推送失败不影响落库这一步
            verify(notificationRepository).save(any());
        }
    }

    @Nested
    @DisplayName("实时推送")
    class Push {

        @Test
        @DisplayName("落库之后推给作者，推的是带主键的那条，不是待插入对象")
        void pushesSavedNotification() {
            when(notificationRepository.save(any())).thenReturn(savedNotification());

            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.PUBLISHED,
                    DiaryAction.APPROVE, REVIEWER, "内容健康，通过"));

            ArgumentCaptor<NotificationVO> captor = ArgumentCaptor.forClass(NotificationVO.class);
            verify(notificationPusher).push(eq(AUTHOR), captor.capture());
            assertEquals(99L, captor.getValue().id());
            assertEquals("DIARY_APPROVED", captor.getValue().type());
        }

        @Test
        @DisplayName("举报结论同样会推送，接收人是举报人而不是作者")
        void pushesReportResultToReporter() {
            when(notificationRepository.save(any())).thenReturn(savedNotification());

            listener.onReportHandled(new ReportHandledEvent(
                    8L, 9L, 5L, "ACCEPTED", REVIEWER, "举报成立", true));

            verify(notificationPusher).push(eq(5L), any());
        }

        @Test
        @DisplayName("不需要通知的事件不推送：作者自己点的提交/撤回不该惊动自己")
        void noPushWhenNotificationNotCreated() {
            listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.DRAFT, DiaryStatus.PENDING,
                    DiaryAction.SUBMIT, AUTHOR, null));

            verify(notificationPusher, never()).push(any(), any());
        }

        @Test
        @DisplayName("仓储返回空（理论上不会发生）时跳过推送，不抛 NPE")
        void skipsPushWhenSavedIsNull() {
            when(notificationRepository.save(any())).thenReturn(null);

            assertDoesNotThrow(() -> listener.onDiaryStatusChanged(new DiaryStatusChangedEvent(
                    3L, AUTHOR, DiaryStatus.PENDING, DiaryStatus.PUBLISHED,
                    DiaryAction.APPROVE, REVIEWER, "通过")));

            verify(notificationPusher, never()).push(any(), any());
        }
    }

    /** 模拟"落库后拿到的带主键对象"。 */
    private static Notification savedNotification() {
        return Notification.restore(99L, AUTHOR, NotificationType.DIARY_APPROVED,
                "你的日记已通过审核", "审核意见：内容健康，通过",
                "/diaries/3", "DIARY", 3L, false, null);
    }
}
