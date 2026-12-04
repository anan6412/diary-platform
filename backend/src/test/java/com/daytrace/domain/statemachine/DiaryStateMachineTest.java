package com.daytrace.domain.statemachine;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.DiaryAction;
import com.daytrace.domain.model.DiaryStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static com.daytrace.domain.model.DiaryAction.APPROVE;
import static com.daytrace.domain.model.DiaryAction.REJECT;
import static com.daytrace.domain.model.DiaryAction.SUBMIT;
import static com.daytrace.domain.model.DiaryAction.TAKEDOWN;
import static com.daytrace.domain.model.DiaryAction.UNPUBLISH;
import static com.daytrace.domain.model.DiaryAction.WITHDRAW;
import static com.daytrace.domain.model.DiaryStatus.DRAFT;
import static com.daytrace.domain.model.DiaryStatus.PENDING;
import static com.daytrace.domain.model.DiaryStatus.PRIVATE;
import static com.daytrace.domain.model.DiaryStatus.PUBLISHED;
import static com.daytrace.domain.model.DiaryStatus.REJECTED;
import static com.daytrace.domain.model.DiaryStatus.TAKEN_DOWN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日记状态机测试。
 *
 * <p>这里刻意做**穷举**而不是挑几个典型场景：状态与动作的笛卡尔积只有 36 种，
 * 全部覆盖的成本极低，而漏掉一条非法转移就可能是一个越权漏洞
 * （例如"已发布的日记能直接再走一次 approve"）。
 *
 * <p>表驱动的好处是：将来新增状态时，只要往 {@link #legalTransitions()} 里补一行，
 * 剩下 30 多种非法组合会自动纳入回归范围。
 */
class DiaryStateMachineTest {

    /* ---------------- 合法转移 ---------------- */

    static Stream<Arguments> legalTransitions() {
        return Stream.of(
                Arguments.of(DRAFT, SUBMIT, PENDING),
                Arguments.of(REJECTED, SUBMIT, PENDING),
                Arguments.of(PRIVATE, SUBMIT, PENDING),
                Arguments.of(PENDING, APPROVE, PUBLISHED),
                Arguments.of(PENDING, REJECT, REJECTED),
                Arguments.of(PENDING, WITHDRAW, DRAFT),
                Arguments.of(PUBLISHED, UNPUBLISH, PRIVATE),
                Arguments.of(PUBLISHED, TAKEDOWN, TAKEN_DOWN)
        );
    }

    @ParameterizedTest(name = "{0} --{1}--> {2}")
    @MethodSource("legalTransitions")
    @DisplayName("合法转移：结果状态正确")
    void legal_transition_should_return_next_status(DiaryStatus from, DiaryAction action, DiaryStatus expected) {
        assertEquals(expected, DiaryStateMachine.next(from, action));
        assertTrue(DiaryStateMachine.canTransit(from, action));
    }

    /* ---------------- 非法转移 ---------------- */

    static Stream<Arguments> illegalTransitions() {
        Set<String> legal = new HashSet<>();
        legalTransitions().forEach(args -> legal.add(key((DiaryStatus) args.get()[0], (DiaryAction) args.get()[1])));

        List<Arguments> illegal = new ArrayList<>();
        for (DiaryStatus from : DiaryStatus.values()) {
            for (DiaryAction action : DiaryAction.values()) {
                if (!legal.contains(key(from, action))) {
                    illegal.add(Arguments.of(from, action));
                }
            }
        }
        return illegal.stream();
    }

    @ParameterizedTest(name = "{0} --{1}--> 应被拒绝")
    @MethodSource("illegalTransitions")
    @DisplayName("非法转移：抛 409 且不改状态")
    void illegal_transition_should_throw(DiaryStatus from, DiaryAction action) {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> DiaryStateMachine.next(from, action));
        assertEquals(ErrorCode.ILLEGAL_STATE_TRANSITION, ex.getErrorCode());
        assertFalse(DiaryStateMachine.canTransit(from, action));
    }

    @Test
    @DisplayName("非法转移覆盖了全部剩余组合（36 - 8 = 28）")
    void illegal_transitions_should_cover_all_remaining_combinations() {
        long total = (long) DiaryStatus.values().length * DiaryAction.values().length;
        assertEquals(total - 8, illegalTransitions().count());
    }

    /* ---------------- 终态与动作清单 ---------------- */

    @Test
    @DisplayName("TAKEN_DOWN 是终态：没有任何可执行动作")
    void taken_down_should_be_terminal() {
        assertTrue(DiaryStateMachine.allowedActions(TAKEN_DOWN).isEmpty());
        for (DiaryAction action : DiaryAction.values()) {
            assertFalse(DiaryStateMachine.canTransit(TAKEN_DOWN, action));
        }
    }

    @Test
    @DisplayName("allowedActions 与转移表一致：待审核最多选项")
    void allowed_actions_should_match_transition_table() {
        assertEquals(Set.of(APPROVE, REJECT, WITHDRAW),
                Set.copyOf(DiaryStateMachine.allowedActions(PENDING)));
        assertEquals(List.of(SUBMIT), DiaryStateMachine.allowedActions(DRAFT));
        assertEquals(Set.of(UNPUBLISH, TAKEDOWN),
                Set.copyOf(DiaryStateMachine.allowedActions(PUBLISHED)));
    }

    @Test
    @DisplayName("null 入参按拒绝处理，不抛空指针")
    void null_input_should_be_rejected_safely() {
        assertFalse(DiaryStateMachine.canTransit(null, SUBMIT));
        assertFalse(DiaryStateMachine.canTransit(DRAFT, null));
        assertTrue(DiaryStateMachine.allowedActions(null).isEmpty());
        assertThrows(BusinessException.class, () -> DiaryStateMachine.next(null, SUBMIT));
        assertThrows(BusinessException.class, () -> DiaryStateMachine.next(DRAFT, null));
    }

    private static String key(DiaryStatus from, DiaryAction action) {
        return from + ":" + action;
    }
}
