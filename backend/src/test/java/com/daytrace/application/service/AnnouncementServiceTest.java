package com.daytrace.application.service;

import com.daytrace.application.dto.AnnouncementVO;
import com.daytrace.application.port.AnnouncementQueryPort;
import com.daytrace.application.query.AnnouncementListItem;
import com.daytrace.application.query.AnnouncementSearchQuery;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Announcement;
import com.daytrace.domain.repository.AnnouncementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 公告用例测试。
 *
 * <p>断言集中在两件事：前台永远拿不到下线内容；
 * 每个状态切换都真的落库（领域对象改了却没 save 是最容易漏的 bug）。
 */
@ExtendWith(MockitoExtension.class)
class AnnouncementServiceTest {

    private static final Long ANNOUNCEMENT_ID = 1L;
    private static final Long OPERATOR_ID = 3L;

    @Mock
    private AnnouncementRepository announcementRepository;

    @Mock
    private AnnouncementQueryPort announcementQueryPort;

    private AnnouncementService service;
    private LoginUser operator;

    @BeforeEach
    void setUp() {
        service = new AnnouncementService(announcementRepository, announcementQueryPort);
        operator = new LoginUser(OPERATOR_ID, "operator", List.of("OPERATOR"),
                List.of("announcement:read", "announcement:manage"), "jti", 0L);
        lenient().when(announcementQueryPort.findById(ANNOUNCEMENT_ID))
                .thenReturn(Optional.of(item("PUBLISHED", "已发布", true)));
    }

    @Test
    @DisplayName("发布：用当前登录用户作发布人，新公告不置顶")
    void createUsesOperatorAsPublisher() {
        when(announcementRepository.save(any(Announcement.class))).thenAnswer(invocation -> {
            Announcement a = invocation.getArgument(0);
            return Announcement.restore(ANNOUNCEMENT_ID, a.getTitle(), a.getContent(),
                    a.getPublisherId(), a.getStatus(), a.isPinned(), null, null);
        });
        // 回读 VO 走读侧端口；这里按"刚保存的那条"返回，验证 create 确实回读了新记录
        when(announcementQueryPort.findById(ANNOUNCEMENT_ID)).thenAnswer(invocation ->
                Optional.of(new AnnouncementListItem(ANNOUNCEMENT_ID, "维护公告", "今晚维护",
                        OPERATOR_ID, "运营", "PUBLISHED", "已发布", false, null, null)));

        AnnouncementVO vo = service.create(operator, "  维护公告  ", "  今晚维护  ");

        ArgumentCaptor<Announcement> captor = ArgumentCaptor.forClass(Announcement.class);
        verify(announcementRepository).save(captor.capture());
        assertEquals(OPERATOR_ID, captor.getValue().getPublisherId());
        assertFalse(captor.getValue().isPinned());
        assertEquals("维护公告", vo.title());
    }

    @Test
    @DisplayName("置顶：保存后的公告 pinned 为 true")
    void pinSavesChange() {
        when(announcementRepository.findById(ANNOUNCEMENT_ID)).thenReturn(Optional.of(published()));

        service.pin(ANNOUNCEMENT_ID);

        ArgumentCaptor<Announcement> captor = ArgumentCaptor.forClass(Announcement.class);
        verify(announcementRepository).save(captor.capture());
        assertTrue(captor.getValue().isPinned());
    }

    @Test
    @DisplayName("下线：置顶位随状态一起收回并落库")
    void offlineClearsPinnedAndSaves() {
        when(announcementRepository.findById(ANNOUNCEMENT_ID)).thenReturn(Optional.of(publishedPinned()));
        when(announcementQueryPort.findById(ANNOUNCEMENT_ID))
                .thenReturn(Optional.of(item("OFFLINE", "已下线", false)));

        service.offline(ANNOUNCEMENT_ID);

        ArgumentCaptor<Announcement> captor = ArgumentCaptor.forClass(Announcement.class);
        verify(announcementRepository).save(captor.capture());
        assertTrue(captor.getValue().isOffline());
        assertFalse(captor.getValue().isPinned());
    }

    @Test
    @DisplayName("软删除：先确认存在，再走仓储删除")
    void deleteRequiresExisting() {
        when(announcementRepository.findById(ANNOUNCEMENT_ID)).thenReturn(Optional.of(published()));

        service.delete(ANNOUNCEMENT_ID);

        verify(announcementRepository).deleteById(ANNOUNCEMENT_ID);
    }

    @Test
    @DisplayName("软删除：不存在的公告抛 404")
    void deleteRejectsMissing() {
        when(announcementRepository.findById(ANNOUNCEMENT_ID)).thenReturn(Optional.empty());

        assertEquals(ErrorCode.ANNOUNCEMENT_NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.delete(ANNOUNCEMENT_ID)).getErrorCode());
    }

    @Test
    @DisplayName("前台详情：下线公告按不存在处理")
    void detailHidesOfflineAnnouncement() {
        when(announcementQueryPort.findById(ANNOUNCEMENT_ID))
                .thenReturn(Optional.of(item("OFFLINE", "已下线", false)));

        assertEquals(ErrorCode.ANNOUNCEMENT_NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.detail(ANNOUNCEMENT_ID)).getErrorCode());
    }

    @Test
    @DisplayName("前台列表：强制只查已发布")
    void publishedListForcesPublishedStatus() {
        when(announcementQueryPort.search(any(AnnouncementSearchQuery.class)))
                .thenReturn(PageResult.empty(1, 10));

        service.publishedList(1, 10);

        ArgumentCaptor<AnnouncementSearchQuery> captor = ArgumentCaptor.forClass(AnnouncementSearchQuery.class);
        verify(announcementQueryPort).search(captor.capture());
        assertEquals("PUBLISHED", captor.getValue().status().name());
        assertFalse(captor.getValue().pinnedOnly());
    }

    @Test
    @DisplayName("置顶列表：已发布 + 只看置顶")
    void pinnedListForcesPinned() {
        when(announcementQueryPort.search(any(AnnouncementSearchQuery.class)))
                .thenReturn(PageResult.empty(1, 10));

        service.pinnedList(1, 10);

        ArgumentCaptor<AnnouncementSearchQuery> captor = ArgumentCaptor.forClass(AnnouncementSearchQuery.class);
        verify(announcementQueryPort).search(captor.capture());
        assertEquals("PUBLISHED", captor.getValue().status().name());
        assertTrue(captor.getValue().pinnedOnly());
    }

    @Test
    @DisplayName("管理端列表：状态不传时不限，能看到下线公告")
    void adminListWithoutStatusSeesAll() {
        when(announcementQueryPort.search(any(AnnouncementSearchQuery.class)))
                .thenReturn(PageResult.empty(1, 10));

        service.adminList(1, 10, null, null, null);

        ArgumentCaptor<AnnouncementSearchQuery> captor = ArgumentCaptor.forClass(AnnouncementSearchQuery.class);
        verify(announcementQueryPort).search(captor.capture());
        assertEquals(null, captor.getValue().status());
        assertEquals(null, captor.getValue().keyword());
    }

    @Test
    @DisplayName("分页转换：VO 保留总数与总页数")
    void pageResultConvertsToVO() {
        when(announcementQueryPort.search(any(AnnouncementSearchQuery.class))).thenReturn(
                PageResult.of(List.of(item("PUBLISHED", "已发布", true)), 26L, 1, 10));

        PageResult<AnnouncementVO> result = service.publishedList(1, 10);

        assertEquals(1, result.records().size());
        assertEquals(26L, result.total());
        assertEquals(3L, result.totalPages());
    }

    private static Announcement published() {
        return Announcement.restore(ANNOUNCEMENT_ID, "标题", "正文", OPERATOR_ID,
                com.daytrace.domain.model.AnnouncementStatus.PUBLISHED, false, null, null);
    }

    private static Announcement publishedPinned() {
        return Announcement.restore(ANNOUNCEMENT_ID, "标题", "正文", OPERATOR_ID,
                com.daytrace.domain.model.AnnouncementStatus.PUBLISHED, true, null, null);
    }

    private static AnnouncementListItem item(String status, String label, boolean pinned) {
        return new AnnouncementListItem(ANNOUNCEMENT_ID, "标题", "正文", OPERATOR_ID, "运营",
                status, label, pinned, LocalDateTime.now(), LocalDateTime.now());
    }
}
