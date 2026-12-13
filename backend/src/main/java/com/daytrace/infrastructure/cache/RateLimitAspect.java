package com.daytrace.infrastructure.cache;

import com.daytrace.application.query.LoginUser;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.annotation.RateLimit;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;

/**
 * 限流切面：解析维度 → 取配额 → 不够就 429，够就放行。
 *
 * <p><b>顺序很关键</b>：{@code @Order(LOWEST_PRECEDENCE)} 让它排在方法级安全拦截器
 * 之后执行。如果排在前面，{@code SecurityContext} 里还没有认证信息，
 * 按用户计数的接口会全部退化成按 IP 计数（同办公室的人互相挤额度，很难排查）。
 * 排在后面还有一个好处：越权请求先被 403 挡掉，不会白白消耗被攻击者的配额。
 *
 * <p><b>维度解析的兜底</b>：注解写 {@code USER} 但当前请求没有登录态（比如将来
 * 把限流加到匿名接口上），自动退化为按 IP 计数。宁可限得粗一点，也不要因为
 * 拿不到用户 id 就直接放行 —— 那等于限流形同虚设。
 */
@Slf4j
@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
public class RateLimitAspect {

    private static final String HEADER_FORWARDED_FOR = "X-Forwarded-For";
    private static final String UNKNOWN = "unknown";

    private final RateLimitService rateLimitService;

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        String dimension = resolveDimension(rateLimit.dimension());
        boolean allowed = rateLimitService.tryAcquire(
                rateLimit.key(), dimension, rateLimit.limit(), Duration.ofSeconds(rateLimit.windowSeconds()));
        if (!allowed) {
            String message = rateLimit.message().isBlank()
                    ? ErrorCode.RATE_LIMITED.getMessage()
                    : rateLimit.message();
            log.info("限流拦截：key={}, dimension={}", rateLimit.key(), dimension);
            throw new BusinessException(ErrorCode.RATE_LIMITED, message);
        }
        return joinPoint.proceed();
    }

    private String resolveDimension(RateLimit.Dimension dimension) {
        if (dimension == RateLimit.Dimension.USER) {
            Long userId = currentUserId();
            if (userId != null) {
                return "user:" + userId;
            }
            // 没有登录态时退化为 IP，而不是给出一个所有匿名请求共享的固定 key
            log.debug("限流维度要求按用户，但当前无登录态，退化为按 IP");
        }
        return "ip:" + currentIp();
    }

    private static Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser.id();
        }
        return null;
    }

    /**
     * 取真实来源 IP。
     *
     * <p>经反向代理后 {@code remoteAddr} 永远是代理地址，必须看 {@code X-Forwarded-For}；
     * 而它可能是"客户端, 代理1, 代理2"这样的链，第一个才是客户端。
     *
     * <p>注意这个头是客户端可以伪造的 —— 所以它只适合做**粗粒度**限流，
     * 不能作为安全边界（真要靠它做鉴权级别的判断，应该在入口代理处覆写该头）。
     */
    private static String currentIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            String forwarded = request.getHeader(HEADER_FORWARDED_FOR);
            if (forwarded != null && !forwarded.isBlank() && !UNKNOWN.equalsIgnoreCase(forwarded)) {
                int comma = forwarded.indexOf(',');
                return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
            }
            String remote = request.getRemoteAddr();
            return remote == null ? UNKNOWN : remote;
        }
        return UNKNOWN;
    }
}
