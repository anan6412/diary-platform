package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 公告聚合规则测试。
 *
 * <p>重点守两条不变量：置顶只能发生在已发布公告上；
 * 一旦下线就必须同时收回置顶位。这两条要是失守，
 * 就会出现"后台说置顶中、前台却什么都看不到"的幽灵状态。
 */
class AnnouncementTest {

    private static final Long PUBLISHER_ID = 3L;
    private static final Long ANNOUNCEMENT_ID = 1L;

    private static Announcement published() {
        return Announcement.publish("  平台维护通知  ", "  本周日凌晨 2:00 维护  ", PUBLISHER_ID);
    }

    @Test
    @DisplayName("发布：默认已发布、不置顶，标题正文去空白")
    void publishDefaults() {
        Announcement announcement = published();

        assertEquals(AnnouncementStatus.PUBLISHED, announcement.getStatus());
        assertFalse(announcement.isPinned());
        assertEquals("平台维护通知", announcement.getTitle());
        assertEquals("本周日凌晨 2:00 维护", announcement.getContent());
        assertEquals(PUBLISHER_ID, announcement.getPublisherId());
    }

    @Test
    @DisplayName("发布：标题为空时拒绝")
    void publishRejectsBlankTitle() {
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class,
                        () -> Announcement.publish("  ", "正文", PUBLISHER_ID)).getErrorCode());
    }

    @Test
    @DisplayName("发布：正文为 null 时拒绝")
    void publishRejectsNullContent() {
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class,
                        () -> Announcement.publish("标题", null, PUBLISHER_ID)).getErrorCode());
    }

    @Test
    @DisplayName("发布：标题超过 100 字时拒绝")
    void publishRejectsTooLongTitle() {
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class,
                        () -> Announcement.publish("标".repeat(101), "正文", PUBLISHER_ID)).getErrorCode());
    }

    @Test
    @DisplayName("发布：发布人不能为空")
    void publishRequiresPublisher() {
        assertEquals(ErrorCode.VALIDATION_ERROR,
                assertThrows(BusinessException.class,
                        () -> Announcement.publish("标题", "正文", null)).getErrorCode());
    }

    @Test
    @DisplayName("编辑：只改标题正文，保留状态与置顶位")
    void editKeepsStatusAndPinned() {
        Announcement pinned = restore(AnnouncementStatus.PUBLISHED, true);

        Announcement edited = pinned.edit("  新标题  ", "  新正文  ");

        assertEquals("新标题", edited.getTitle());
        assertEquals("新正文", edited.getContent());
        assertEquals(AnnouncementStatus.PUBLISHED, edited.getStatus());
        assertTrue(edited.isPinned());
        assertEquals(PUBLISHER_ID, edited.getPublisherId());
    }

    @Test
    @DisplayName("置顶：已发布公告可置顶")
    void pinPublishedAnnouncement() {
        assertTrue(published().pin().isPinned());
    }

    @Test
    @DisplayName("置顶：已下线公告拒绝置顶")
    void pinRejectsOfflineAnnouncement() {
        Announcement offline = restore(AnnouncementStatus.OFFLINE, false);

        BusinessException e = assertThrows(BusinessException.class, offline::pin);

        assertEquals(ErrorCode.ANNOUNCEMENT_NOT_PUBLISHED, e.getErrorCode());
    }

    @Test
    @DisplayName("下线：同时收回置顶位")
    void offlineClearsPinned() {
        Announcement pinned = restore(AnnouncementStatus.PUBLISHED, true);

        Announcement offline = pinned.offline();

        assertEquals(AnnouncementStatus.OFFLINE, offline.getStatus());
        assertFalse(offline.isPinned());
    }

    @Test
    @DisplayName("重新发布：恢复为已发布但不自动置顶")
    void republishDoesNotRestorePinned() {
        Announcement offline = restore(AnnouncementStatus.OFFLINE, false);

        Announcement republished = offline.republish();

        assertEquals(AnnouncementStatus.PUBLISHED, republished.getStatus());
        assertFalse(republished.isPinned());
    }

    @Test
    @DisplayName("取消置顶：不影响发布状态")
    void unpinKeepsStatus() {
        Announcement republished = restore(AnnouncementStatus.PUBLISHED, true).unpin();

        assertFalse(republished.isPinned());
        assertTrue(republished.isPublished());
    }

    @Test
    @DisplayName("状态还原：null 按已发布处理，与建表默认值一致")
    void restoreNullStatusDefaultsToPublished() {
        Announcement restored = Announcement.restore(ANNOUNCEMENT_ID, "标题", "正文", PUBLISHER_ID,
                null, false, null, null);

        assertEquals(AnnouncementStatus.PUBLISHED, restored.getStatus());
    }

    @Test
    @DisplayName("状态枚举：库里的 1/0 正确映射")
    void statusValueMapping() {
        assertEquals(1, AnnouncementStatus.PUBLISHED.getValue());
        assertEquals(0, AnnouncementStatus.OFFLINE.getValue());
        assertEquals(AnnouncementStatus.PUBLISHED, AnnouncementStatus.of(1));
        assertEquals(AnnouncementStatus.OFFLINE, AnnouncementStatus.of(0));
        assertEquals(AnnouncementStatus.PUBLISHED, AnnouncementStatus.of(null));
    }

    private static Announcement restore(AnnouncementStatus status, boolean pinned) {
        return Announcement.restore(ANNOUNCEMENT_ID, "标题", "正文", PUBLISHER_ID,
                status, pinned, null, null);
    }
}
