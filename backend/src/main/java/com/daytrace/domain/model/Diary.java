package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.statemachine.DiaryStateMachine;
import lombok.Getter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;

/**
 * 日记聚合根 —— 本项目最核心的领域对象。
 *
 * <p>它守护三类规则，且只守护这三类：
 * <ol>
 *   <li><b>内容本身是否合法</b>：标题长度、正文长度、日记日期不能是未来；</li>
 *   <li><b>谁能改</b>：只有作者本人；</li>
 *   <li><b>什么状态能改</b>：审核中不能改（否则审核的是旧内容）、已发布不能直接改
 *       （否则可以「先过审再换稿」绕过人工审核）。</li>
 * </ol>
 *
 * <p>「当前用户有没有 diary:update:own 这个权限码」不在这里判断 —— 那是安全层的事；
 * 这里只回答「就算你有权限，这个操作对这条数据成立吗」。
 *
 * <p>所有修改方法都返回新实例而不是原地 set，原因有二：聚合是不可变对象，
 * 可以放心在事务里传递而不担心被别处偷偷改掉；同时仓储写入时"改了哪些字段"一目了然。
 */
@Getter
public class Diary {

    /** 与 {@code diary.title} 的列宽保持一致，避免"校验通过但入库截断"。 */
    private static final int MAX_TITLE_LENGTH = 100;

    /** TEXT 列上限约 64KB，按 UTF-8 中文 3 字节算约 21000 字，留一点余量取 20000。 */
    private static final int MAX_CONTENT_LENGTH = 20000;

    /** 允许直接改内容的状态：草稿、被驳回、私密。审核中与已发布的都不在其中。 */
    private static final Set<DiaryStatus> EDITABLE_STATUSES =
            Set.of(DiaryStatus.DRAFT, DiaryStatus.REJECTED, DiaryStatus.PRIVATE);

    private final Long id;
    private final Long authorId;
    private final String title;
    private final String content;
    private final String summary;
    private final String mood;
    private final boolean publicVisible;
    private final DiaryStatus status;
    private final LocalDate diaryDate;
    private final int wordCount;
    private final LocalDateTime publishedAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    private Diary(Long id, Long authorId, String title, String content, String summary, String mood,
                  boolean publicVisible, DiaryStatus status, LocalDate diaryDate, int wordCount,
                  LocalDateTime publishedAt, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.authorId = authorId;
        this.title = title;
        this.content = content;
        this.summary = summary;
        this.mood = mood;
        this.publicVisible = publicVisible;
        this.status = status;
        this.diaryDate = diaryDate;
        this.wordCount = wordCount;
        this.publishedAt = publishedAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** 仓储从数据库还原时使用，不做任何校验：库里已有的数据就是既成事实。 */
    public static Diary restore(Long id, Long authorId, String title, String content, String summary,
                                String mood, boolean publicVisible, DiaryStatus status, LocalDate diaryDate,
                                int wordCount, LocalDateTime publishedAt,
                                LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new Diary(id, authorId, title, content, summary, mood, publicVisible,
                status == null ? DiaryStatus.DRAFT : status, diaryDate, wordCount,
                publishedAt, createdAt, updatedAt);
    }

    /**
     * 新建一篇日记。
     *
     * <p>新建一律落在 {@link DiaryStatus#DRAFT}：即使作者勾了"公开"，也得先提交审核。
     * 否则"新建即公开"就是一个绕过审核的后门。
     *
     * @param publicVisible 作者的公开意愿，提交审核时会强制置为 {@code true}
     */
    public static Diary draft(Long authorId, String title, String content,
                              LocalDate diaryDate, boolean publicVisible) {
        if (authorId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "作者不能为空");
        }
        String safeTitle = requireTitle(title);
        String safeContent = requireContent(content);
        LocalDate safeDate = requireDiaryDate(diaryDate);
        return new Diary(null, authorId, safeTitle, safeContent, null, null, publicVisible,
                DiaryStatus.DRAFT, safeDate, countWords(safeContent), null, null, null);
    }

    /* ---------------- 归属与可编辑性 ---------------- */

    public boolean isOwnedBy(Long userId) {
        return userId != null && Objects.equals(authorId, userId);
    }

    /** 作者的写操作统一先过这一关，抛出的 403 比"查不到"更容易定位问题。 */
    public void assertOwnedBy(Long userId) {
        if (!isOwnedBy(userId)) {
            throw new BusinessException(ErrorCode.DIARY_NOT_OWNED);
        }
    }

    public boolean isEditable() {
        return EDITABLE_STATUSES.contains(status);
    }

    /** 详情接口据此告诉前端"这篇能不能点编辑/删除"，避免前端复制一份状态判断。 */
    public boolean isPublicVisible() {
        return publicVisible;
    }

    /* ---------------- 内容修改 ---------------- */

    /**
     * 修改标题 / 正文 / 日期 / 公开意愿。
     *
     * <p>审核中的日记不允许改：审核员看的是提交时的那一版，作者在审核期间换稿，
     * 等于让审核结论对应到另一篇内容上。
     */
    public Diary edit(String title, String content, LocalDate diaryDate, boolean publicVisible) {
        if (!isEditable()) {
            throw new BusinessException(ErrorCode.ILLEGAL_STATE_TRANSITION,
                    "「%s」的日记不能直接修改，请先撤回或转为私密".formatted(status.getLabel()));
        }
        String safeTitle = requireTitle(title);
        String safeContent = requireContent(content);
        LocalDate safeDate = requireDiaryDate(diaryDate);
        return new Diary(id, authorId, safeTitle, safeContent, summary, mood, publicVisible,
                status, safeDate, countWords(safeContent), publishedAt, createdAt, updatedAt);
    }

    /* ---------------- 状态流转 ---------------- */

    /** 提交审核：草稿 / 驳回 / 私密 → 待审核，同时明确公开意愿。 */
    public Diary submit() {
        DiaryStatus to = DiaryStateMachine.next(status, DiaryAction.SUBMIT);
        return transition(to, true, publishedAt);
    }

    /** 撤回申请：待审核 → 草稿。公开意愿保留，作者改完可以直接再提交。 */
    public Diary withdraw() {
        DiaryStatus to = DiaryStateMachine.next(status, DiaryAction.WITHDRAW);
        return transition(to, false, publishedAt);
    }

    /** 审核通过：待审核 → 已发布，首次发布时记录发布时间。 */
    public Diary approve() {
        DiaryStatus to = DiaryStateMachine.next(status, DiaryAction.APPROVE);
        LocalDateTime publishTime = publishedAt == null ? LocalDateTime.now() : publishedAt;
        return transition(to, true, publishTime);
    }

    /** 审核驳回：待审核 → 已驳回。驳回理由由审核流水承载，不塞进日记本身。 */
    public Diary reject() {
        DiaryStatus to = DiaryStateMachine.next(status, DiaryAction.REJECT);
        return transition(to, false, publishedAt);
    }

    /** 作者收回：已发布 → 私密。 */
    public Diary unpublish() {
        DiaryStatus to = DiaryStateMachine.next(status, DiaryAction.UNPUBLISH);
        return transition(to, false, publishedAt);
    }

    /** 管理员强制下架：已发布 → 已下架，终态。 */
    public Diary takedown() {
        DiaryStatus to = DiaryStateMachine.next(status, DiaryAction.TAKEDOWN);
        return transition(to, false, publishedAt);
    }

    private Diary transition(DiaryStatus to, boolean visible, LocalDateTime publishTime) {
        return new Diary(id, authorId, title, content, summary, mood, visible, to,
                diaryDate, wordCount, publishTime, createdAt, updatedAt);
    }

    /* ---------------- 校验与工具 ---------------- */

    /**
     * 字数统计按「非空白字符」计，中文一个字算一个。
     *
     * <p>用 {@code codePoints()} 而不是 {@code length()}：后者会把一个 emoji 算成两个，
     * 而前端编辑器显示的是「字符数」。
     */
    public static int countWords(String content) {
        if (content == null) {
            return 0;
        }
        return (int) content.codePoints()
                .filter(codePoint -> !Character.isWhitespace(codePoint))
                .count();
    }

    private static String requireTitle(String title) {
        String value = title == null ? "" : title.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "标题不能为空");
        }
        if (value.codePointCount(0, value.length()) > MAX_TITLE_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "标题最多 " + MAX_TITLE_LENGTH + " 个字");
        }
        return value;
    }

    private static String requireContent(String content) {
        String value = content == null ? "" : content.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "正文不能为空");
        }
        if (value.codePointCount(0, value.length()) > MAX_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "正文最多 " + MAX_CONTENT_LENGTH + " 个字");
        }
        return value;
    }

    /**
     * 日记日期允许补写过去，但不允许写未来 —— 日记的本质是"已经发生的事"。
     * 不传时默认今天，省掉前端一个必填项。
     */
    private static LocalDate requireDiaryDate(LocalDate diaryDate) {
        LocalDate value = diaryDate == null ? LocalDate.now() : diaryDate;
        if (value.isAfter(LocalDate.now())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "日记日期不能晚于今天");
        }
        return value;
    }
}
