package com.daytrace.interfaces.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 密码强度校验器测试。
 *
 * <p>覆盖的正是"用户会怎么绕过前端校验"的那几类输入：纯数字、纯字母、太短、带空格。
 */
class PasswordStrengthValidatorTest {

    private final PasswordStrengthValidator validator = new PasswordStrengthValidator();

    @ParameterizedTest
    @DisplayName("合法密码：8-20 位且同时含字母与数字")
    @ValueSource(strings = {"abc12345", "Diary@2026", "Ab1!defghij012345678"})
    void should_accept_valid_passwords(String password) {
        assertTrue(validator.isValid(password, null));
    }

    @ParameterizedTest
    @DisplayName("非法密码：纯数字、纯字母、过短、过长、含空格或中文")
    @ValueSource(strings = {
            "12345678",            // 纯数字
            "abcdefgh",            // 纯字母
            "Ab1",                 // 过短
            "Abcdefghij0123456789X", // 21 位，过长
            "abc 12345",           // 含空格
            "密码abc12345",          // 含中文
            "abc12345\n"           // 含换行
    })
    void should_reject_weak_passwords(String password) {
        assertFalse(validator.isValid(password, null));
    }

    @ParameterizedTest
    @DisplayName("null 放行，交给 @NotBlank 报错，避免重复提示")
    @NullSource
    void should_pass_null_to_not_blank(String password) {
        assertTrue(validator.isValid(password, null));
    }

    @Test
    @DisplayName("边界：恰好 8 位与 20 位都应通过")
    void should_accept_boundary_lengths() {
        assertTrue(validator.isValid("abcd1234", null));
        assertTrue(validator.isValid("abcd1234efgh5678ijkl", null));
        assertFalse(validator.isValid("abcd123", null));
    }
}
