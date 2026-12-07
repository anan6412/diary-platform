package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 公告聚合根。
 *
 * <p>公告的规则不多，但每一条都挡着一个具体的事故：
 * <ol>
 *   <li><b>标题、正文必填且有上限</b>：标题对应 {@code VARCHAR(100)}，
 *       正文按 2 万字封顶（{@code TEXT} 列宽远大于此，超出后前台列表会被一篇长文拖垮）；</li>
 *   <li><b>下线的公告不能置顶</b>：置顶位是稀缺资源，把一条前台看不见的公告挂在顶部，
 *       运营后台看着"已置顶"、用户却什么都没有，是最难排查的一类假故障；</li>
 *   <li><b>下线时自动取消置顶</b>：与上一条对称，状态切换必须自己维护这个不变量，
 *       不能指望运营在点了"下线"之后还记得再点一次"取消置顶"。</li>
 * </ol>
 *
 * <p>「有没有 {@code announcement:manage} 权限」不在这里判断 —— 那是安全层的事。
 * 这里只回答「就算你是运营，这一次操作本身合不合法」。
 *
 * <p>软删除不进入领域模型：{@code deleted} 是存储层的可见性标记，
 * 由 MyBatis-Plus 的 {@code @TableLogic} 自动追加过滤条件；
 * 领域对象只表示"还存在"的公告，删掉之后本就不该被还原出来。
 */
@Getter
public class Announcement {

    /** 与 {@code announcement.title} 列宽一致。 */
    public static final int MAX_TITLE_LENGTH = 100;

    /** 正文上限：远小于 TEXT 列宽，避免一条公告把列表接口撑爆。 */
    public static final int MAX_CONTENT_LENGTH = 20000;

    private final Long id;
    private final String title;
    private final String content;
    private final Long publisherId;
    private final AnnouncementStatus status;
    private final boolean pinned;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    private Announcement(Long id, String title, String content, Long publisherId,
                         AnnouncementStatus status, boolean pinned,
                         LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.title = title;
        this.content = content;
        this.publisherId = publisherId;
        this.status = status;
        this.pinned = pinned;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** 仓储还原，不做校验：库里已有的数据就是既成事实。 */
    public static Announcement restore(Long id, String title, String content, Long publisherId,
                                       AnnouncementStatus status, boolean pinned,
                                       LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new Announcement(id, title, content, publisherId,
                status == null ? AnnouncementStatus.PUBLISHED : status,
                pinned, createdAt, updatedAt);
    }

    /**
     * 发布新公告。
     *
     * <p>默认"已发布、不置顶"：新公告先进入前台列表，要不要置顶是另一次显式操作，
     * 避免运营填完表单顺手一勾就把别的公告挤下去。
     */
    public static Announcement publish(String title, String content, Long publisherId) {
        if (publisherId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "发布人不能为空");
        }
        return new Announcement(null, requireTitle(title), requireContent(content), publisherId,
                AnnouncementStatus.PUBLISHED, false, null, null);
    }

    /** 修改标题与正文；状态、置顶位、发布人都不随编辑变化。 */
    public Announcement edit(String title, String content) {
        return new Announcement(id, requireTitle(title), requireContent(content), publisherId,
                status, pinned, createdAt, updatedAt);
    }

    /**
     * 置顶。
     *
     * <p>只允许已发布的公告置顶：下线内容占着置顶位，前台看不见、后台又以为在推，
     * 这种"静默失效"比直接报错更难发现。
     */
    public Announcement pin() {
        if (!status.isPublished()) {
            throw new BusinessException(ErrorCode.ANNOUNCEMENT_NOT_PUBLISHED,
                    "已下线的公告不能置顶，请先重新发布");
        }
        return new Announcement(id, title, content, publisherId, status, true, createdAt, updatedAt);
    }

    /** 取消置顶：任何状态都可以做，纯粹是收回一个展示位。 */
    public Announcement unpin() {
        return new Announcement(id, title, content, publisherId, status, false, createdAt, updatedAt);
    }

    /** 下线：同时收回置顶位，保证"置顶的一定是前台可见的"这条不变量。 */
    public Announcement offline() {
        return new Announcement(id, title, content, publisherId,
                AnnouncementStatus.OFFLINE, false, createdAt, updatedAt);
    }

    /** 重新发布：不自动恢复置顶，置顶需要运营再次显式确认。 */
    public Announcement republish() {
        return new Announcement(id, title, content, publisherId,
                AnnouncementStatus.PUBLISHED, false, createdAt, updatedAt);
    }

    public boolean isPublished() {
        return status.isPublished();
    }

    public boolean isOffline() {
        return status == AnnouncementStatus.OFFLINE;
    }

    /* ---------------- 校验 ---------------- */

    private static String requireTitle(String title) {
        String value = title == null ? "" : title.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "公告标题不能为空");
        }
        int length = value.codePointCount(0, value.length());
        if (length > MAX_TITLE_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "公告标题最多 " + MAX_TITLE_LENGTH + " 个字");
        }
        return value;
    }

    private static String requireContent(String content) {
        String value = content == null ? "" : content.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "公告正文不能为空");
        }
        if (value.codePointCount(0, value.length()) > MAX_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "公告正文最多 " + MAX_CONTENT_LENGTH + " 个字");
        }
        return value;
    }
}
