package com.daytrace.application.query;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.AnnouncementStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 公告查询条件的行为：前台两个工厂方法强制约束、管理端状态解析、分页与关键字规范化。
 *
 * <p>重点是状态写错时必须抛 {@link BusinessException}（最终映射成 400），
 * 而不是让 {@code Enum.valueOf} 的 {@link IllegalArgumentException} 冒到全局兜底变成 500 ——
 * 后者会让客户端以为是自己传对了、服务端崩了。
 */
class AnnouncementSearchQueryTest {

    @Test
    @DisplayName("前台列表：强制已发布、不带关键字、非置顶筛选")
    void publishedForcesPublishedAndNoKeyword() {
        AnnouncementSearchQuery query = AnnouncementSearchQuery.published(1, 10);

        assertEquals(AnnouncementStatus.PUBLISHED, query.status());
        assertFalse(query.pinnedOnly());
        assertNull(query.keyword());
    }

    @Test
    @DisplayName("前台置顶区：已发布 + 只取置顶")
    void pinnedForcesPinned() {
        AnnouncementSearchQuery query = AnnouncementSearchQuery.pinned(1, 10);

        assertEquals(AnnouncementStatus.PUBLISHED, query.status());
        assertTrue(query.pinnedOnly());
    }

    @Test
    @DisplayName("管理端：状态为 null 或空白时不限")
    void adminNullStatusMeansAll() {
        assertNull(AnnouncementSearchQuery.admin(1, 10, null, null, null).status());
        assertNull(AnnouncementSearchQuery.admin(1, 10, "   ", null, null).status());
    }

    @Test
    @DisplayName("管理端：状态大小写不敏感且忽略首尾空格")
    void adminParsesStatusCaseInsensitively() {
        assertEquals(AnnouncementStatus.OFFLINE,
                AnnouncementSearchQuery.admin(1, 10, "offline", null, null).status());
        assertEquals(AnnouncementStatus.PUBLISHED,
                AnnouncementSearchQuery.admin(1, 10, "  Published  ", null, null).status());
    }

    @Test
    @DisplayName("管理端：状态写错抛业务异常（400），不是 500")
    void adminRejectsUnknownStatusAsBusinessError() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> AnnouncementSearchQuery.admin(1, 10, "PUBLISH", null, null));

        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
    }

    @Test
    @DisplayName("管理端：onlyPinned 传 null 视为 false")
    void adminNullPinnedOnlyMeansFalse() {
        assertFalse(AnnouncementSearchQuery.admin(1, 10, null, null, null).pinnedOnly());
        assertTrue(AnnouncementSearchQuery.admin(1, 10, null, Boolean.TRUE, null).pinnedOnly());
    }

    @Test
    @DisplayName("分页规范化：页码至少 1、size 兜底 10、上限 100")
    void normalizesPaging() {
        AnnouncementSearchQuery zero = AnnouncementSearchQuery.published(0, 0);
        assertEquals(1, zero.page());
        assertEquals(10, zero.size());

        assertEquals(100, AnnouncementSearchQuery.published(1, 5000).size());

        AnnouncementSearchQuery negativePage = AnnouncementSearchQuery.published(-3, 7);
        assertEquals(1, negativePage.page());
        assertEquals(7, negativePage.size());
    }

    @Test
    @DisplayName("关键字：空白折叠成 null，正常值去掉首尾空格")
    void normalizesKeyword() {
        assertNull(AnnouncementSearchQuery.admin(1, 10, null, null, "   ").keyword());
        assertEquals("停服维护",
                AnnouncementSearchQuery.admin(1, 10, null, null, "  停服维护  ").keyword());
    }
}
