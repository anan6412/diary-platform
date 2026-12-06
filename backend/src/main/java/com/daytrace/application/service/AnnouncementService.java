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
import com.daytrace.domain.model.AnnouncementStatus;
import com.daytrace.domain.repository.AnnouncementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 公告用例。
 *
 * <p>两个视角分开：
 * <ul>
 *   <li>前台只读 —— 列表、详情都强制 {@code PUBLISHED}，下线公告对普通用户等同不存在；</li>
 *   <li>管理端读写 —— 发布、编辑、置顶、取消置顶、下线、重新发布、软删除。
 *       每个写操作都先经领域对象校验，再落库，最后回读 VO 给前端。</li>
 * </ul>
 *
 * <p>权限不做在这里：能力级由 Controller 的 {@code @PreAuthorize} 拦截
 * （{@code announcement:read} / {@code announcement:manage}），
 * 与 {@code ReportHandleService} 的分工一致。
 *
 * <p>软删除走 {@code repository.deleteById(id)}，由 PO 上的 {@code @TableLogic} 改写为 UPDATE，
 * 因此删除后所有查询都看不到，但库里仍留痕。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnnouncementService {

    private final AnnouncementRepository announcementRepository;
    private final AnnouncementQueryPort announcementQueryPort;

    /* ---------------- 前台 ---------------- */

    /** 前台列表：置顶优先，同组按最新在前。 */
    @Transactional(readOnly = true)
    public PageResult<AnnouncementVO> publishedList(int page, int size) {
        return toVO(announcementQueryPort.search(AnnouncementSearchQuery.published(page, size)));
    }

    /** 前台置顶区：只取已发布且置顶的公告。 */
    @Transactional(readOnly = true)
    public PageResult<AnnouncementVO> pinnedList(int page, int size) {
        return toVO(announcementQueryPort.search(AnnouncementSearchQuery.pinned(page, size)));
    }

    /** 前台详情：下线公告按"不存在"处理，不泄露内容。 */
    @Transactional(readOnly = true)
    public AnnouncementVO detail(Long id) {
        AnnouncementListItem item = requireItem(id);
        if (!AnnouncementStatus.PUBLISHED.name().equals(item.status())) {
            throw new BusinessException(ErrorCode.ANNOUNCEMENT_NOT_FOUND);
        }
        return AnnouncementVO.of(item);
    }

    /* ---------------- 管理端 ---------------- */

    /** 管理端列表：可以看到已下线的公告。 */
    @Transactional(readOnly = true)
    public PageResult<AnnouncementVO> adminList(
            int page, int size, String status, Boolean pinnedOnly, String keyword) {
        return toVO(announcementQueryPort.search(
                AnnouncementSearchQuery.admin(page, size, status, pinnedOnly, keyword)));
    }

    @Transactional(readOnly = true)
    public AnnouncementVO adminDetail(Long id) {
        return AnnouncementVO.of(requireItem(id));
    }

    /** 发布：发布人取当前登录用户，不信任前端传来的 ID。 */
    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO create(LoginUser operator, String title, String content) {
        Announcement created = announcementRepository.save(
                Announcement.publish(title, content, operator.id()));
        log.info("公告发布：announcementId={}, operatorId={}", created.getId(), operator.id());
        return requireVO(created.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO update(Long id, String title, String content) {
        Announcement updated = requireAnnouncement(id).edit(title, content);
        announcementRepository.save(updated);
        log.info("公告修改：announcementId={}", id);
        return requireVO(id);
    }

    /** 置顶：领域层保证只有已发布公告可置顶。 */
    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO pin(Long id) {
        announcementRepository.save(requireAnnouncement(id).pin());
        log.info("公告置顶：announcementId={}", id);
        return requireVO(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO unpin(Long id) {
        announcementRepository.save(requireAnnouncement(id).unpin());
        log.info("公告取消置顶：announcementId={}", id);
        return requireVO(id);
    }

    /** 下线：领域层同时收回置顶位。 */
    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO offline(Long id) {
        announcementRepository.save(requireAnnouncement(id).offline());
        log.info("公告下线：announcementId={}", id);
        return requireVO(id);
    }

    /** 重新发布：不自动恢复置顶。 */
    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO republish(Long id) {
        announcementRepository.save(requireAnnouncement(id).republish());
        log.info("公告重新发布：announcementId={}", id);
        return requireVO(id);
    }

    /** 软删除：记录留库，前台与管理端都不再可见。 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireAnnouncement(id);
        announcementRepository.deleteById(id);
        log.info("公告软删除：announcementId={}", id);
    }

    /* ---------------- 内部 ---------------- */

    private Announcement requireAnnouncement(Long id) {
        return announcementRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ANNOUNCEMENT_NOT_FOUND));
    }

    private AnnouncementListItem requireItem(Long id) {
        return announcementQueryPort.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ANNOUNCEMENT_NOT_FOUND));
    }

    private AnnouncementVO requireVO(Long id) {
        return AnnouncementVO.of(requireItem(id));
    }

    private static PageResult<AnnouncementVO> toVO(PageResult<AnnouncementListItem> result) {
        return PageResult.of(result.records().stream().map(AnnouncementVO::of).toList(),
                result.total(), result.page(), result.size());
    }
}
