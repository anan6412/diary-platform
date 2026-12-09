package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 站内通知领域测试。
 *
 * <p>重点不在"能不能创建"，而在两处容易做错的选择：
 * 超长内容<b>截断</b>而不是抛异常（通知是副作用，不能反噬主流程）；
 * 必填项缺失<b>必须</b>抛异常（那是编程错误，安静吞掉会让通知发到一个不存在的用户）。
 */
class NotificationTest {

    @Nested
    @DisplayName("创建")
    class Create {

        @Test
        @DisplayName("正常创建：未读、无主键、类型与关联业务都保留")
        void createOk() {
            Notification n = Notification.create(4L, NotificationType.DIARY_APPROVED,
                    "你的日记已通过审核", "审核意见：内容健康", "/diaries/3", "DIARY", 3L);

            assertNull(n.getId());
            assertEquals(4L, n.getUserId());
            assertEquals(NotificationType.DIARY_APPROVED, n.getType());
            assertEquals("/diaries/3", n.getLink());
            assertEquals("DIARY", n.getBizType());
            assertEquals(3L, n.getBizId());
            assertFalse(n.isRead());
            assertTrue(n.isUnread());
        }

        @Test
        @DisplayName("缺接收者直接拒绝：没有接收者的通知是日志，不是通知")
        void createWithoutUserRejected() {
            BusinessException e = assertThrows(BusinessException.class, () -> Notification.create(
                    null, NotificationType.SYSTEM, "标题", null, null, null, null));
            assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        }

        @Test
        @DisplayName("标题为空或全空白都拒绝")
        void createWithBlankTitleRejected() {
            assertThrows(BusinessException.class, () -> Notification.create(
                    4L, NotificationType.SYSTEM, null, null, null, null, null));
            assertThrows(BusinessException.class, () -> Notification.create(
                    4L, NotificationType.SYSTEM, "   ", null, null, null, null));
        }

        @Test
        @DisplayName("类型为 null 时落到 SYSTEM，而不是让列表接口后续 NPE")
        void createWithNullTypeFallsBackToSystem() {
            Notification n = Notification.create(4L, null, "标题", null, null, null, null);
            assertEquals(NotificationType.SYSTEM, n.getType());
        }

        @Test
        @DisplayName("超长标题截断到列宽 100，不抛异常")
        void longTitleTruncated() {
            String title = "标".repeat(150);
            Notification n = Notification.create(4L, NotificationType.SYSTEM, title, null, null, null, null);
            assertEquals(100, n.getTitle().length());
        }

        @Test
        @DisplayName("超长正文截断到列宽 500，不抛异常")
        void longContentTruncated() {
            String content = "正".repeat(800);
            Notification n = Notification.create(4L, NotificationType.SYSTEM, "标题", content, null, null, null);
            assertEquals(500, n.getContent().length());
        }

        @Test
        @DisplayName("空白正文归一为 null，避免前端渲染出一个空段落")
        void blankContentBecomesNull() {
            Notification n = Notification.create(4L, NotificationType.SYSTEM, "标题", "   ", null, null, null);
            assertNull(n.getContent());
        }

        @Test
        @DisplayName("首尾空白被裁掉")
        void titleTrimmed() {
            Notification n = Notification.create(4L, NotificationType.SYSTEM, "  标题  ", null, null, null, null);
            assertEquals("标题", n.getTitle());
        }
    }

    @Nested
    @DisplayName("标记已读")
    class MarkRead {

        @Test
        @DisplayName("未读 -> 已读，其他字段不变")
        void markReadOnce() {
            Notification n = Notification.create(4L, NotificationType.DIARY_APPROVED,
                    "标题", "正文", "/diaries/3", "DIARY", 3L).markRead();

            assertTrue(n.isRead());
            assertFalse(n.isUnread());
            assertEquals("标题", n.getTitle());
            assertEquals(3L, n.getBizId());
        }

        @Test
        @DisplayName("重复标记返回同一实例，不产生新对象")
        void markReadIsIdempotent() {
            Notification read = Notification.create(4L, NotificationType.SYSTEM,
                    "标题", null, null, null, null).markRead();
            assertSame(read, read.markRead());
        }
    }

    @Nested
    @DisplayName("类型还原")
    class TypeOf {

        @Test
        @DisplayName("按名称还原，忽略大小写")
        void knownType() {
            assertEquals(NotificationType.DIARY_APPROVED, NotificationType.of("diary_approved"));
            assertEquals(NotificationType.REPORT_REJECTED, NotificationType.of("REPORT_REJECTED"));
        }

        @Test
        @DisplayName("未知或空值回落到 SYSTEM：一条脏数据不该让整个列表打不开")
        void unknownFallsBack() {
            assertEquals(NotificationType.SYSTEM, NotificationType.of("SOMETHING_NEW"));
            assertEquals(NotificationType.SYSTEM, NotificationType.of(null));
            assertEquals(NotificationType.SYSTEM, NotificationType.of("  "));
        }

        @Test
        @DisplayName("每个类型都有中文标签")
        void everyTypeHasLabel() {
            for (NotificationType type : NotificationType.values()) {
                assertTrue(type.getLabel() != null && !type.getLabel().isBlank(), type.name());
            }
        }
    }
}
