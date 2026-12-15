package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 评论聚合根。
 *
 * <p>评论看似简单，但守护的规则每一条都挡着一个具体的问题：
 * <ol>
 *   <li><b>内容非空且有上限</b>：{@code VARCHAR(500)} 列宽，空白评论没有信息量，
 *       超长评论会把列表接口撑爆；</li>
 *   <li><b>评论是对已公开内容的行为</b>：只能评论已发布且公开的日记 —— 这一条在
 *       应用层结合 {@code Diary} 判断（评论聚合根不依赖日记，保持领域边界）；</li>
 *   <li><b>隐藏是终态</b>：违规评论被隐藏后不能随意恢复，见 {@link CommentStatus}；</li>
 *   <li><b>评论可删不可改</b>：没有 edit 方法。可编辑的评论会被用来"先发好评再换内容"，
 *       或把一条已被处理的违规评论改头换面。</li>
 * </ol>
 *
 * <p>「有没有 comment:create 权限」不在这里判断 —— 那是安全层的事。
 * 这里只回答「就算你能评论，这一次操作本身合不合法」。
 */
@Getter
public class Comment {

    /** 与 {@code comment.content} 列宽一致。 */
    public static final int MAX_CONTENT_LENGTH = 500;

    private final Long id;
    private final Long diaryId;
    private final Long authorId;
    private final String content;
    private final CommentStatus status;
    private final Long hiddenBy;
    private final LocalDateTime hiddenAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    private Comment(Long id, Long diaryId, Long authorId, String content, CommentStatus status,
                    Long hiddenBy, LocalDateTime hiddenAt, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.diaryId = diaryId;
        this.authorId = authorId;
        this.content = content;
        this.status = status;
        this.hiddenBy = hiddenBy;
        this.hiddenAt = hiddenAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** 仓储还原，不做校验：库里已有的数据就是既成事实。 */
    public static Comment restore(Long id, Long diaryId, Long authorId, String content,
                                  CommentStatus status, Long hiddenBy, LocalDateTime hiddenAt,
                                  LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new Comment(id, diaryId, authorId, content,
                status == null ? CommentStatus.VISIBLE : status,
                hiddenBy, hiddenAt, createdAt, updatedAt);
    }

    /** 发表评论：状态一律从 VISIBLE 开始，没有"发表即隐藏"这种入口。 */
    public static Comment create(Long diaryId, Long authorId, String content) {
        if (diaryId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "评论目标日记不能为空");
        }
        if (authorId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "评论人不能为空");
        }
        return new Comment(null, diaryId, authorId, requireContent(content),
                CommentStatus.VISIBLE, null, null, null, null);
    }

    /* ---------------- 查询 ---------------- */

    public boolean isWrittenBy(Long userId) {
        return userId != null && Objects.equals(authorId, userId);
    }

    public boolean isVisible() {
        return status.isVisible();
    }

    /* ---------------- 处置 ---------------- */

    /**
     * 隐藏违规评论。
     *
     * <p>已隐藏的不能重复隐藏：重复操作说明前端状态没刷新，与其静默成功掩盖问题，
     * 不如明确拒绝，让调用方重新拉取最新状态。
     */
    public Comment hide(Long operatorId) {
        if (!isVisible()) {
            throw new BusinessException(ErrorCode.COMMENT_ALREADY_HIDDEN,
                    "该评论已「" + status.getLabel() + "」，不能重复隐藏");
        }
        if (operatorId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "隐藏操作人不能为空");
        }
        return new Comment(id, diaryId, authorId, content, CommentStatus.HIDDEN,
                operatorId, LocalDateTime.now(), createdAt, updatedAt);
    }

    /* ---------------- 校验 ---------------- */

    private static String requireContent(String content) {
        String value = content == null ? "" : content.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.COMMENT_CONTENT_REQUIRED);
        }
        if (value.codePointCount(0, value.length()) > MAX_CONTENT_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "评论最多 " + MAX_CONTENT_LENGTH + " 个字");
        }
        return value;
    }
}
