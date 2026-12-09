package com.daytrace.application.service;

import com.daytrace.application.dto.NotificationVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Notification;
import com.daytrace.domain.model.NotificationType;
import com.daytrace.domain.repository.NotificationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 站内通知用例测试。
 *
 * <p>所有用例都盯着同一个前提：<b>查询条件只能来自当前登录用户</b>。
 * 三个读方法各有一个用例断言"传给仓储的 userId 是 principal 的 id"，
 * 而不是方法参数 —— 这是防止水平越权最容易被忽略的一层。
 */
@ExtendWith(MockitoExtension.class)
class NotificationApplicationServiceTest {

    private static final LoginUser ALICE =
            new LoginUser(4L, "alice", List.of("USER"), List.of("notification:read"), "jti-1", 0L);

    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private NotificationApplicationService service;

    private static Notification sample(long id, boolean read) {
        return Notification.restore(id, 4L, NotificationType.DIARY_APPROVED, "你的日记已通过审核",
                "审核意见：内容健康", "/diaries/3", "DIARY", 3L, read, LocalDateTime.now());
    }

    @Nested
    @DisplayName("我的通知")
    class ListMine {

        @Test
        @DisplayName("总数 0 时直接返回空页，不再多查一次列表")
        void emptyShortCircuit() {
            when(notificationRepository.count(4L, false)).thenReturn(0L);

            PageResult<NotificationVO> result = service.listMine(ALICE, 1, 10, null);

            assertEquals(0, result.records().size());
            assertEquals(0, result.total());
            verify(notificationRepository, never()).findPage(anyLong(), anyBoolean(), anyInt(), anyInt());
        }

        @Test
        @DisplayName("正常分页：VO 带中文标签，未读标记映射正确")
        void mapsToVO() {
            when(notificationRepository.count(4L, false)).thenReturn(2L);
            when(notificationRepository.findPage(4L, false, 1, 10))
                    .thenReturn(List.of(sample(11L, false), sample(12L, true)));

            PageResult<NotificationVO> result = service.listMine(ALICE, 1, 10, null);

            assertEquals(2, result.total());
            assertEquals(1, result.totalPages());
            NotificationVO first = result.records().get(0);
            assertEquals("DIARY_APPROVED", first.type());
            assertEquals("日记通过", first.typeLabel());
            assertFalse(first.read());
            assertTrue(result.records().get(1).read());
        }

        @Test
        @DisplayName("unreadOnly=true 时把过滤条件下推到仓储，而不是取回内存再筛")
        void unreadFilterPassedDown() {
            when(notificationRepository.count(4L, true)).thenReturn(1L);
            when(notificationRepository.findPage(4L, true, 1, 10)).thenReturn(List.of(sample(11L, false)));

            PageResult<NotificationVO> result = service.listMine(ALICE, 1, 10, true);

            assertEquals(1, result.total());
            assertFalse(result.records().get(0).read());
        }

        @Test
        @DisplayName("unreadOnly 传 null 视为全部，前端两个页签共用同一接口")
        void nullTreatedAsAll() {
            when(notificationRepository.count(4L, false)).thenReturn(0L);

            service.listMine(ALICE, 1, 10, null);

            verify(notificationRepository).count(4L, false);
        }
    }

    @Nested
    @DisplayName("未读数")
    class UnreadCount {

        @Test
        @DisplayName("只查当前用户的未读")
        void countsOwnUnread() {
            when(notificationRepository.countUnread(4L)).thenReturn(3L);

            assertEquals(3L, service.unreadCount(ALICE));
            verify(notificationRepository).countUnread(4L);
        }
    }

    @Nested
    @DisplayName("标记已读")
    class MarkRead {

        @Test
        @DisplayName("属于自己：成功且无返回值")
        void markOwnRead() {
            when(notificationRepository.markRead(11L, 4L)).thenReturn(1);

            service.markRead(ALICE, 11L);

            verify(notificationRepository).markRead(11L, 4L);
        }

        @Test
        @DisplayName("不属于自己或不存在：统一 40410，不区分两种情况")
        void markOthersReadRejected() {
            when(notificationRepository.markRead(99L, 4L)).thenReturn(0);

            BusinessException e = assertThrows(BusinessException.class, () -> service.markRead(ALICE, 99L));

            assertEquals(ErrorCode.NOTIFICATION_NOT_FOUND, e.getErrorCode());
        }

        @Test
        @DisplayName("全部标已读返回实际条数")
        void markAll() {
            when(notificationRepository.markAllRead(4L)).thenReturn(5);

            assertEquals(5, service.markAllRead(ALICE));
        }

        @Test
        @DisplayName("本来就没有未读时返回 0，不算错误")
        void markAllWhenNothingUnread() {
            when(notificationRepository.markAllRead(4L)).thenReturn(0);

            assertEquals(0, service.markAllRead(ALICE));
        }
    }
}
