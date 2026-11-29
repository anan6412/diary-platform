package com.daytrace.interfaces.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

/**
 * {@link PasswordStrength} 的校验实现。
 *
 * <p>对 {@code null} 返回 {@code true}：空值由 {@code @NotBlank} 负责报错，
 * 两个注解各管一件事，避免同一个字段弹出两条重复提示。
 */
public class PasswordStrengthValidator implements ConstraintValidator<PasswordStrength, String> {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 20;
    private static final Pattern HAS_LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern HAS_DIGIT = Pattern.compile("\\d");
    /** 只允许可打印 ASCII，挡掉空格、中文、控制字符。 */
    private static final Pattern ALLOWED_CHARS = Pattern.compile("^[\\x21-\\x7E]+$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        if (value.length() < MIN_LENGTH || value.length() > MAX_LENGTH) {
            return false;
        }
        if (!ALLOWED_CHARS.matcher(value).matches()) {
            return false;
        }
        return HAS_LETTER.matcher(value).find() && HAS_DIGIT.matcher(value).find();
    }
}
