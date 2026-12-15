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
 * 评论聚合根测试。
 *
 * <p>不启动 Spring、不连数据库，纯领域规则验证 —— 与 {@code ReportTest} 同一风格。
 * 覆盖三条守护规则：内容长度边界、隐藏是终态、评论可删不可改（没有 edit 方法可测，
 * 由编译期保证）。
 */
class CommentTest {

    @Test
    @DisplayName("发表评论：内容 trim 后保存，初始状态可见")
    void createTrimsAndDefaultsVisible() {
        Comment comment = Comment.create(10L, 5L, "  写得真好  ");

        assertEquals("写得真好", comment.getContent());
        assertEquals(CommentStatus.VISIBLE, comment.getStatus());
        assertTrue(comment.isVisible());
    }

    @Test
    @DisplayName("空评论被拒绝")
    void blankContentRejected() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> Comment.create(10L, 5L, "   "));
        assertEquals(ErrorCode.COMMENT_CONTENT_REQUIRED, ex.getErrorCode());
    }

    @Test
    @DisplayName("null 评论内容被拒绝")
    void nullContentRejected() {
        assertThrows(BusinessException.class, () -> Comment.create(10L, 5L, null));
    }

    @Test
    @DisplayName("超过 500 字的评论被拒绝")
    void tooLongContentRejected() {
        String longContent = "字".repeat(Comment.MAX_CONTENT_LENGTH + 1);
        assertThrows(BusinessException.class, () -> Comment.create(10L, 5L, longContent));
    }

    @Test
    @DisplayName("恰好 500 字的评论通过")
    void maxLengthContentAccepted() {
        String content = "字".repeat(Comment.MAX_CONTENT_LENGTH);
        assertEquals(content, Comment.create(10L, 5L, content).getContent());
    }

    @Test
    @DisplayName("隐藏后状态变为 HIDDEN，记录操作人与时间")
    void hideChangesState() {
        Comment visible = Comment.restore(1L, 10L, 5L, "内容", CommentStatus.VISIBLE,
                null, null, null, null);

        Comment hidden = visible.hide(99L);

        assertEquals(CommentStatus.HIDDEN, hidden.getStatus());
        assertFalse(hidden.isVisible());
        assertEquals(99L, hidden.getHiddenBy());
        assertTrue(hidden.getHiddenAt() != null);
    }

    @Test
    @DisplayName("重复隐藏被拒绝：隐藏是终态")
    void hideTwiceRejected() {
        Comment hidden = Comment.restore(1L, 10L, 5L, "内容", CommentStatus.HIDDEN,
                99L, null, null, null);

        BusinessException ex = assertThrows(BusinessException.class, () -> hidden.hide(100L));
        assertEquals(ErrorCode.COMMENT_ALREADY_HIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("隐藏时操作人为空被拒绝")
    void hideWithoutOperatorRejected() {
        Comment visible = Comment.restore(1L, 10L, 5L, "内容", CommentStatus.VISIBLE,
                null, null, null, null);
        assertThrows(BusinessException.class, () -> visible.hide(null));
    }

    @Test
    @DisplayName("isWrittenBy：只有评论本人为 true")
    void isWrittenBy() {
        Comment comment = Comment.create(10L, 5L, "内容");
        assertTrue(comment.isWrittenBy(5L));
        assertFalse(comment.isWrittenBy(6L));
        assertFalse(comment.isWrittenBy(null));
    }

    @Test
    @DisplayName("CommentStatus.of：null 按可见还原")
    void statusOfNullDefaultsVisible() {
        assertEquals(CommentStatus.VISIBLE, CommentStatus.of(null));
        assertEquals(CommentStatus.HIDDEN, CommentStatus.of("hidden"));
    }
}
