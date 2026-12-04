package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日记聚合根的领域规则测试。
 *
 * <p>重点覆盖三类容易出错的地方：字数统计口径、可编辑状态的边界、
 * 状态流转时 {@code visibility} 的连带变化。这三处一旦写错，
 * 表现都是"接口返回 200 但数据不对"，比抛异常更难发现。
 */
class DiaryTest {

    private static final Long AUTHOR_ID = 4L;

    private static Diary draft() {
        return Diary.draft(AUTHOR_ID, "立冬后的第一个早晨", "早上六点半醒来，窗外有雾。",
                LocalDate.now().minusDays(1), false);
    }

    /* ---------------- 新建 ---------------- */

    @Test
    @DisplayName("新建：无论是否勾选公开，初始状态都是草稿")
    void draft_should_always_start_as_draft() {
        Diary hidden = Diary.draft(AUTHOR_ID, "标题", "正文", null, false);
        Diary wanted = Diary.draft(AUTHOR_ID, "标题", "正文", null, true);

        assertEquals(DiaryStatus.DRAFT, hidden.getStatus());
        assertEquals(DiaryStatus.DRAFT, wanted.getStatus());
        assertFalse(hidden.isPublicVisible());
        assertTrue(wanted.isPublicVisible());
        assertNull(hidden.getPublishedAt());
        assertNull(hidden.getId());
    }

    @Test
    @DisplayName("新建：日期为空时默认今天")
    void draft_should_default_diary_date_to_today() {
        Diary diary = Diary.draft(AUTHOR_ID, "标题", "正文", null, false);
        assertEquals(LocalDate.now(), diary.getDiaryDate());
    }

    @Test
    @DisplayName("新建：日期不能是未来")
    void draft_should_reject_future_date() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> Diary.draft(AUTHOR_ID, "标题", "正文", LocalDate.now().plusDays(1), false));
        assertEquals(ErrorCode.VALIDATION_ERROR, ex.getErrorCode());
    }

    @Test
    @DisplayName("新建：标题与正文必填，标题最长 100 字")
    void draft_should_validate_title_and_content() {
        assertThrows(BusinessException.class, () -> Diary.draft(AUTHOR_ID, "   ", "正文", null, false));
        assertThrows(BusinessException.class, () -> Diary.draft(AUTHOR_ID, "标题", "  ", null, false));
        assertThrows(BusinessException.class,
                () -> Diary.draft(AUTHOR_ID, "字".repeat(101), "正文", null, false));
        assertThrows(BusinessException.class, () -> Diary.draft(null, "标题", "正文", null, false));
    }

    @Test
    @DisplayName("新建：标题两端空白被裁剪")
    void draft_should_trim_title() {
        Diary diary = Diary.draft(AUTHOR_ID, "  标题  ", "正文", null, false);
        assertEquals("标题", diary.getTitle());
    }

    /* ---------------- 字数 ---------------- */

    @Test
    @DisplayName("字数：按非空白字符计，换行与空格不计")
    void word_count_should_ignore_whitespace() {
        assertEquals(4, Diary.countWords("今天 很\n好"));
        assertEquals(0, Diary.countWords("   \n\t "));
        assertEquals(0, Diary.countWords(null));
    }

    @Test
    @DisplayName("字数：emoji 按一个字符计，不按两个 char 计")
    void word_count_should_treat_emoji_as_one_character() {
        assertEquals(1, Diary.countWords("🌧"));
        assertEquals(3, Diary.countWords("雨🌧天"));
    }

    /* ---------------- 编辑 ---------------- */

    @Test
    @DisplayName("编辑：草稿可改，字数随之更新")
    void edit_should_update_content_and_word_count() {
        Diary edited = draft().edit("新标题", "短短一句。", LocalDate.now(), true);

        assertEquals("新标题", edited.getTitle());
        assertEquals(5, edited.getWordCount());
        assertTrue(edited.isPublicVisible());
        assertEquals(DiaryStatus.DRAFT, edited.getStatus());
    }

    @Test
    @DisplayName("编辑：审核中的日记不可改（否则审核结论对应的是旧内容）")
    void edit_should_reject_pending_diary() {
        Diary pending = draft().submit();
        BusinessException ex = assertThrows(BusinessException.class,
                () -> pending.edit("改标题", "改正文", null, true));
        assertEquals(ErrorCode.ILLEGAL_STATE_TRANSITION, ex.getErrorCode());
    }

    @Test
    @DisplayName("编辑：已发布的日记不可直接改（防止先过审再换稿）")
    void edit_should_reject_published_diary() {
        Diary published = draft().submit().approve();
        assertThrows(BusinessException.class, () -> published.edit("改标题", "改正文", null, true));
        assertFalse(published.isEditable());
    }

    @Test
    @DisplayName("编辑：被驳回与私密状态允许改")
    void edit_should_allow_rejected_and_private() {
        Diary rejected = draft().submit().reject();
        Diary priv = draft().submit().approve().unpublish();

        assertTrue(rejected.isEditable());
        assertTrue(priv.isEditable());
        assertEquals("改后", rejected.edit("改后", "正文", null, true).getTitle());
    }

    /* ---------------- 状态流转的连带效果 ---------------- */

    @Test
    @DisplayName("提交：草稿 → 待审核，并强制标记为公开意愿")
    void submit_should_set_public_and_pending() {
        Diary submitted = Diary.draft(AUTHOR_ID, "标题", "正文", null, false).submit();

        assertEquals(DiaryStatus.PENDING, submitted.getStatus());
        assertTrue(submitted.isPublicVisible());
        assertNull(submitted.getPublishedAt());
    }

    @Test
    @DisplayName("通过：待审核 → 已发布，并记录发布时间")
    void approve_should_stamp_published_at() {
        Diary published = draft().submit().approve();

        assertEquals(DiaryStatus.PUBLISHED, published.getStatus());
        assertNotNull(published.getPublishedAt());
        assertTrue(published.isPublicVisible());
    }

    @Test
    @DisplayName("撤回：待审核 → 草稿，公开意愿被收回")
    void withdraw_should_return_to_draft() {
        Diary withdrawn = draft().submit().withdraw();

        assertEquals(DiaryStatus.DRAFT, withdrawn.getStatus());
        assertFalse(withdrawn.isPublicVisible());
    }

    @Test
    @DisplayName("驳回：待审核 → 已驳回，内容不再对外可见")
    void reject_should_hide_content() {
        Diary rejected = draft().submit().reject();

        assertEquals(DiaryStatus.REJECTED, rejected.getStatus());
        assertFalse(rejected.isPublicVisible());
    }

    @Test
    @DisplayName("转为私密：已发布 → 私密，且从公开流移除")
    void unpublish_should_hide_published_content() {
        Diary priv = draft().submit().approve().unpublish();

        assertEquals(DiaryStatus.PRIVATE, priv.getStatus());
        assertFalse(priv.isPublicVisible());
        assertNotNull(priv.getPublishedAt(), "发布时间作为历史保留，不因转为私密而清空");
    }

    @Test
    @DisplayName("下架：已发布 → 已下架，终态")
    void takedown_should_be_final() {
        Diary takenDown = draft().submit().approve().takedown();

        assertEquals(DiaryStatus.TAKEN_DOWN, takenDown.getStatus());
        assertFalse(takenDown.isPublicVisible());
        assertThrows(BusinessException.class, takenDown::submit);
    }

    @Test
    @DisplayName("连续流转：驳回后重提 → 再次通过")
    void resubmit_after_reject_should_work() {
        Diary again = draft().submit().reject().submit().approve();
        assertEquals(DiaryStatus.PUBLISHED, again.getStatus());
    }

    /* ---------------- 归属 ---------------- */

    @Test
    @DisplayName("归属：非作者操作被拒绝，作者本人放行")
    void ownership_should_be_enforced() {
        Diary diary = draft();

        assertTrue(diary.isOwnedBy(AUTHOR_ID));
        assertFalse(diary.isOwnedBy(99L));
        assertFalse(diary.isOwnedBy(null));

        BusinessException ex = assertThrows(BusinessException.class, () -> diary.assertOwnedBy(99L));
        assertEquals(ErrorCode.DIARY_NOT_OWNED, ex.getErrorCode());
        diary.assertOwnedBy(AUTHOR_ID);
    }

    @Test
    @DisplayName("状态还原：非法状态字符串直接失败，不静默降级为草稿")
    void status_of_should_fail_fast_on_unknown_code() {
        assertEquals(DiaryStatus.PUBLISHED, DiaryStatus.of("published"));
        assertThrows(IllegalArgumentException.class, () -> DiaryStatus.of("ARCHIVED"));
        assertEquals(DiaryStatus.DRAFT, DiaryStatus.of(null));
    }
}
