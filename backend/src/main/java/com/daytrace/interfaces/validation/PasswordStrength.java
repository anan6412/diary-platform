package com.daytrace.interfaces.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 密码强度校验注解。
 *
 * <p>规则：8–20 位，必须同时包含字母与数字，允许常见符号。
 * 前端也会做同样的提示，但**后端必须独立校验一次**——前端的校验只是体验，
 * 直接调接口可以完全绕过它。
 *
 * <p>不允许弱口令（纯数字、纯字母）是为了在答辩时能说明：即便用户图省事，
 * 也无法把 {@code 12345678} 注册进系统。
 */
@Documented
@Constraint(validatedBy = PasswordStrengthValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface PasswordStrength {

    String message() default "密码需为 8-20 位，且同时包含字母和数字";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
