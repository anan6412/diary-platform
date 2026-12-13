package com.daytrace.interfaces.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流。
 *
 * <p>标在 Controller 方法上，由 {@link RateLimitAspect} 在方法执行<b>之前</b>拦截。
 * 计数放在 Redis，所以多实例部署时额度是全局限额而不是"每台机器一份"——
 * 这一点很关键：单机计数器在扩容后等于把限制乘以实例数，是最常见的一种"限流失效"。
 *
 * <p><b>为什么做成注解而不是过滤器</b>：不同接口的额度完全不是一个量级
 * （登录 10 次/分、写日记 20 次/天、举报 10 次/天），写成注解就能在方法上方
 * 一眼看到这个接口的额度，不出现"限流规则全在一张表里、谁也不敢改"的局面。
 *
 * <p>用法：
 * <pre>{@code
 * @RateLimit(key = "diary:create", limit = 20, windowSeconds = 86400,
 *            message = "今天写的日记有点多，明天再来吧")
 * }</pre>
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 逻辑名，会拼进 Redis 键。同一接口固定一个，不同维度自动隔开。 */
    String key();

    /** 时间窗口内允许的次数。 */
    int limit();

    /** 窗口长度（秒）。86400 表示按天。 */
    int windowSeconds() default 60;

    /**
     * 计数维度。
     *
     * <p>{@link Dimension#USER} 按登录用户计（同一个人换 IP 也躲不掉），
     * {@link Dimension#IP} 按来源 IP 计（登录这种还没有身份的接口只能这样）。
     */
    Dimension dimension() default Dimension.USER;

    /** 触发限流时给用户看的提示；留空则用错误码里的默认文案。 */
    String message() default "";

    /** 计数维度。 */
    enum Dimension {
        /** 按当前登录用户主键。 */
        USER,
        /** 按来源 IP。 */
        IP
    }
}
