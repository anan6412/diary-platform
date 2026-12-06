package com.daytrace.infrastructure.audit;

import com.daytrace.application.port.OperationLogAppender;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.OperationLogEntry;
import com.daytrace.interfaces.annotation.AuditLog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 操作审计切面：拦截标注了 {@link AuditLog} 的接口方法，成功与失败都留痕。
 *
 * <h2>失败也要记</h2>
 * 最容易出问题的写法是"只在正常返回时记日志"。审计真正要回答的问题是
 * "谁在什么时候试图删掉别人的日记"，这类请求压根不会正常返回——
 * {@code @PreAuthorize} 直接抛 {@code AccessDeniedException}。
 * 所以这里用 {@code try/catch/finally} 包住 {@code proceed()}，异常原样抛出、照记不误。
 *
 * <h2>顺序：为什么排在最外层</h2>
 * {@link Order} 取 {@code HIGHEST_PRECEDENCE + 100}，比 Spring Security 的方法级鉴权
 * （order ≈ 200）和事务拦截器（{@code LOWEST_PRECEDENCE}）都靠外。这样：
 * <ul>
 *   <li>越权请求会被切面捕获，记为 {@code success = 0}；</li>
 *   <li>事务在切面内部提交，提交失败（如死锁）也会被记成失败，而不是"看着成功"。</li>
 * </ul>
 *
 * <h2>能记到什么、记不到什么</h2>
 * 切面只能拦截"已经进入方法"的调用。因此：
 * <ul>
 *   <li>✅ 业务异常、权限不足、登录失败、审核驳回等 —— 全部留痕；</li>
 *   <li>❌ {@code @Valid} 校验失败、路径参数类型不匹配 —— 这些在参数解析阶段就抛出，
 *       方法还没被调用，<b>不会</b>留下记录。这类请求由统一的 400 响应兜底，
 *       要全量覆盖只能上 Filter，代价是拿不到业务动作语义，这里不做。</li>
 * </ul>
 *
 * <h2>不拖慢业务</h2>
 * 组装在本线程完成（{@code RequestContextHolder} 只在请求线程有效），落库交给
 * {@code OperationLogAppender} 的异步实现。整段记录逻辑再套一层 try/catch：
 * 审计失败最多丢一条日志，绝不允许让用户的日记保存失败。
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
@RequiredArgsConstructor
@Slf4j
public class OperationLogAspect {

    /** 与 {@code sys_operation_log.detail} 的列宽一致。 */
    private static final int MAX_DETAIL_LENGTH = 1000;
    private static final int MAX_IP_LENGTH = 64;

    private final OperationLogAppender appender;
    private final SensitiveDataMasker masker;
    private final ObjectMapper objectMapper;

    @Around("@annotation(auditLog)")
    public Object record(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long startedAt = System.nanoTime();
        LocalDateTime occurredAt = LocalDateTime.now();
        Throwable failure = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable throwable) {
            failure = throwable;
            throw throwable;
        } finally {
            try {
                int costMs = (int) ((System.nanoTime() - startedAt) / 1_000_000L);
                appender.append(buildEntry(joinPoint, auditLog, failure, costMs, occurredAt));
            } catch (Exception loggingError) {
                // 审计是旁路能力，坏了不能连累主流程
                log.warn("操作审计记录失败，已忽略：{}", loggingError.toString());
            }
        }
    }

    private OperationLogEntry buildEntry(ProceedingJoinPoint joinPoint, AuditLog auditLog,
                                         Throwable failure, int costMs, LocalDateTime occurredAt) {
        HttpServletRequest request = currentRequest();
        LoginUser operator = currentOperator();

        Long userId = operator == null ? null : operator.id();
        String username = operator == null ? usernameFromArgs(joinPoint.getArgs()) : operator.username();

        return new OperationLogEntry(
                userId,
                username,
                auditLog.module(),
                auditLog.action(),
                request == null ? null : request.getMethod(),
                request == null ? null : truncate(request.getRequestURI(), 255),
                request == null ? null : truncate(clientIp(request), MAX_IP_LENGTH),
                failure == null,
                costMs,
                summarizeArguments(joinPoint),
                occurredAt);
    }

    /**
     * 生成参数摘要：只收 {@code @RequestBody} 与 {@code @PathVariable}。
     *
     * <p>其余参数（{@code LoginUser}、{@code HttpServletRequest}、{@code BindingResult}）要么
     * 是框架对象、要么携带令牌，没有审计价值，直接跳过。
     */
    private String summarizeArguments(ProceedingJoinPoint joinPoint) {
        if (!(joinPoint.getSignature() instanceof MethodSignature signature)) {
            return null;
        }
        Method method = signature.getMethod();
        Annotation[][] parameterAnnotations = method.getParameterAnnotations();
        String[] parameterNames = signature.getParameterNames();
        Object[] args = joinPoint.getArgs();

        Map<String, Object> parts = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg == null || arg instanceof LoginUser
                    || arg instanceof HttpServletRequest || arg instanceof HttpServletResponse
                    || arg instanceof BindingResult) {
                continue;
            }
            Annotation[] annotations = i < parameterAnnotations.length
                    ? parameterAnnotations[i] : new Annotation[0];

            if (has(annotations, RequestBody.class)) {
                parts.put("body", maskBody(arg));
            } else if (has(annotations, PathVariable.class)) {
                String name = parameterNames != null && i < parameterNames.length
                        ? parameterNames[i] : "path" + i;
                parts.put(name, arg);
            }
        }

        if (parts.isEmpty()) {
            return null;
        }
        try {
            return truncate(objectMapper.writeValueAsString(parts), MAX_DETAIL_LENGTH);
        } catch (Exception e) {
            return "{\"error\":\"参数摘要生成失败\"}";
        }
    }

    private Object maskBody(Object arg) {
        try {
            JsonNode masked = masker.toMaskedNode(arg);
            return masked;
        } catch (Exception e) {
            // 序列化不了就只留类型名，绝不退化到 toString()——那可能把密码打出来
            return "(无法序列化：" + arg.getClass().getSimpleName() + ")";
        }
    }

    private static boolean has(Annotation[] annotations, Class<? extends Annotation> type) {
        for (Annotation annotation : annotations) {
            if (annotation.annotationType() == type) {
                return true;
            }
        }
        return false;
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private static LoginUser currentOperator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }
        return authentication.getPrincipal() instanceof LoginUser operator ? operator : null;
    }

    /**
     * 未认证请求（登录失败、注册）没有 principal，尽力从请求体里取 {@code username}。
     *
     * <p>支持两种写法：record 的访问器 {@code username()} 与 JavaBean 的 {@code getUsername()}。
     * 取不到就是 {@code null}，不影响日志写入 —— 登录失败的记录靠 IP + 时间同样能定位。
     */
    private static String usernameFromArgs(Object[] args) {
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            for (String accessor : new String[]{"username", "getUsername"}) {
                try {
                    Method method = arg.getClass().getMethod(accessor);
                    if (method.getReturnType() != String.class) {
                        continue;
                    }
                    Object value = method.invoke(arg);
                    if (value instanceof String text && !text.isBlank()) {
                        return text;
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // 方法不存在或不可访问，换下一个写法
                }
            }
        }
        return null;
    }

    /**
     * 取客户端 IP：有代理时 {@code X-Forwarded-For} 是逗号分隔的链，第一段才是真实客户端。
     */
    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",", 2)[0].trim();
            if (!first.isEmpty() && !"unknown".equalsIgnoreCase(first)) {
                return first;
            }
        }
        return request.getRemoteAddr();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 1) + "…";
    }
}
