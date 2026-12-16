package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 互动聚合根测试。
 *
 * <p>重点守两条领域规则：不能给自己互动、类型必须合法。
 * 聚合很薄，测试也集中在创建这一入口上。
 */
class ReactionTest {

    @Test
    @DisplayName("create：点赞他人日记成功，字段正确")
    void createLikeSuccess() {
        Reaction reaction = Reaction.create(10L, 2L, ReactionType.LIKE, 1L);

        assertEquals(10L, reaction.getDiaryId());
        assertEquals(2L, reaction.getUserId());
        assertEquals(ReactionType.LIKE, reaction.getType());
        assertTrue(reaction.isType(ReactionType.LIKE));
        assertFalse(reaction.isType(ReactionType.FAVORITE));
    }

    @Test
    @DisplayName("create：收藏他人日记成功")
    void createFavoriteSuccess() {
        Reaction reaction = Reaction.create(10L, 2L, ReactionType.FAVORITE, 1L);
        assertEquals(ReactionType.FAVORITE, reaction.getType());
        assertNotNull(reaction);
    }

    @Test
    @DisplayName("create：不能给自己的日记点赞")
    void cannotLikeOwnDiary() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> Reaction.create(10L, 1L, ReactionType.LIKE, 1L));
        assertEquals(ErrorCode.REACTION_NOT_ALLOWED_ON_OWN, ex.getErrorCode());
    }

    @Test
    @DisplayName("create：不能收藏自己的日记")
    void cannotFavoriteOwnDiary() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> Reaction.create(10L, 1L, ReactionType.FAVORITE, 1L));
        assertEquals(ErrorCode.REACTION_NOT_ALLOWED_ON_OWN, ex.getErrorCode());
    }

    @Test
    @DisplayName("create：日记 ID 不能为空")
    void diaryIdRequired() {
        assertThrows(BusinessException.class,
                () -> Reaction.create(null, 2L, ReactionType.LIKE, 1L));
    }

    @Test
    @DisplayName("create：用户 ID 不能为空")
    void userIdRequired() {
        assertThrows(BusinessException.class,
                () -> Reaction.create(10L, null, ReactionType.LIKE, 1L));
    }

    @Test
    @DisplayName("isOwnedBy：只有互动人本人为 true")
    void isOwnedBy() {
        Reaction reaction = Reaction.create(10L, 2L, ReactionType.LIKE, 1L);
        assertTrue(reaction.isOwnedBy(2L));
        assertFalse(reaction.isOwnedBy(3L));
        assertFalse(reaction.isOwnedBy(null));
    }
}
