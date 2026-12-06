package com.daytrace.infrastructure.audit;

import com.daytrace.application.port.OperationLogAppender;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.OperationLogEntry;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.LoginRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审计切面测试。
 *
 * <p>切面本身不做业务判断，它只回答四个问题：记不记得下来、身份对不对、
 * 密码有没有漏、失败能不能记。下面每个用例对应其中一个。
 *
 * <p>用一个假的 {@code SampleController} 取真实 {@code Method}，而不是 mock
 * {@code Method}：参数上的 {@code @RequestBody / @PathVariable} 注解要靠反射读取，
 * mock 出来的方法拿不到注解，测出来的"通过"没有意义。
 */
@ExtendWith(MockitoExtension.class)
class OperationLogAspectTest {

    private static final Long OPERATOR_ID = 1L;

    @Mock
    private OperationLogAppender appender;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private OperationLogAspect aspect;

    @BeforeEach
    void setUp() {
        aspect = new OperationLogAspect(
                appender, new SensitiveDataMasker(objectMapper), objectMapper);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser(OPERATOR_ID, "alice", List.of("USER"),
                        List.of("diary:update:own"), "jti", 0L), null, List.of()));

        MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/diaries/9");
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("X-Forwarded-For", "1.2.3.4, 10.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("正常返回：记下操作人、路径、真实 IP 与耗时")
    void recordsSuccessfulCall() throws Throwable {
        ProceedingJoinPoint joinPoint = joinPointWith(
                new Object[]{9L, new LoginRequest("alice", "User@123")});
        when(joinPoint.proceed()).thenReturn("ok");

        aspect.record(joinPoint, auditLogOf());

        OperationLogEntry entry = captureEntry();
        assertTrue(entry.success());
        assertEquals("日记", entry.module());
        assertEquals("编辑日记", entry.action());
        assertEquals("PUT", entry.method());
        assertEquals("/api/diaries/9", entry.uri());
        assertEquals("1.2.3.4", entry.ip(), "多级代理时取 X-Forwarded-For 的第一段");
        assertEquals(OPERATOR_ID, entry.userId());
        assertEquals("alice", entry.username());
        assertTrue(entry.costMs() >= 0);
        assertNotNull(entry.createdAt());
    }

    @Test
    @DisplayName("抛业务异常：异常原样抛出，同时留下 success=false 的记录")
    void recordsFailedCallAndRethrows() throws Throwable {
        ProceedingJoinPoint joinPoint = joinPointWith(
                new Object[]{9L, new LoginRequest("alice", "User@123")});
        when(joinPoint.proceed()).thenThrow(new BusinessException(ErrorCode.DIARY_NOT_OWNED));

        assertThrows(BusinessException.class, () -> aspect.record(joinPoint, auditLogOf()));

        OperationLogEntry entry = captureEntry();
        assertFalse(entry.success(), "失败的写操作才是最需要审计的那一条");
    }

    @Test
    @DisplayName("请求体里的密码被遮成 ***，正文里不出现明文密码")
    void masksPasswordInDetail() throws Throwable {
        ProceedingJoinPoint joinPoint = joinPointWith(
                new Object[]{9L, new LoginRequest("alice", "User@123")});
        when(joinPoint.proceed()).thenReturn("ok");

        aspect.record(joinPoint, auditLogOf());

        String detail = captureEntry().detail();
        assertNotNull(detail);
        assertTrue(detail.contains("***"), "密码位置应显示 ***");
        assertFalse(detail.contains("User@123"), "明文密码绝不能进审计表");
        assertTrue(detail.contains("alice"), "用户名本身不是凭据，保留以便定位");
        assertTrue(detail.contains("\"id\":9"), "路径参数要记，否则不知道操作的是哪条数据");
    }

    @Test
    @DisplayName("登录失败（未认证）：userId 为空，用户名尽力从请求体补")
    void keepsUsernameWhenAnonymous() throws Throwable {
        SecurityContextHolder.clearContext();
        ProceedingJoinPoint joinPoint = joinPointWith(
                new Object[]{9L, new LoginRequest("bob", "Wrong@123")});
        when(joinPoint.proceed()).thenReturn("ok");

        aspect.record(joinPoint, auditLogOf());

        OperationLogEntry entry = captureEntry();
        assertNull(entry.userId(), "还没认证成功，没有用户主键");
        assertEquals("bob", entry.username(), "否则登录失败记录只能靠 IP 定位");
    }

    @Test
    @DisplayName("没有 HTTP 上下文（如内部调用）也能记录，只是路径与 IP 为空")
    void recordsWithoutRequestContext() throws Throwable {
        RequestContextHolder.resetRequestAttributes();
        ProceedingJoinPoint joinPoint = joinPointWith(
                new Object[]{9L, new LoginRequest("alice", "User@123")});
        when(joinPoint.proceed()).thenReturn("ok");

        aspect.record(joinPoint, auditLogOf());

        OperationLogEntry entry = captureEntry();
        assertNull(entry.uri());
        assertNull(entry.ip());
        assertNull(entry.method());
        assertTrue(entry.success());
    }

    @Test
    @DisplayName("摘要超过列宽时截断到 1000 字符，不会让 insert 失败")
    void truncatesLongDetail() throws Throwable {
        Method method = SampleController.class.getMethod("longAction", LongBody.class);
        ProceedingJoinPoint joinPoint = mockJoinPoint(method, new String[]{"body"},
                new Object[]{new LongBody("a".repeat(3000))});
        when(joinPoint.proceed()).thenReturn("ok");

        aspect.record(joinPoint, method.getAnnotation(AuditLog.class));

        String detail = captureEntry().detail();
        assertNotNull(detail);
        assertTrue(detail.length() <= 1000, "实际长度 " + detail.length());
        assertTrue(detail.endsWith("…"));
    }

    @Test
    @DisplayName("写日志失败不能影响业务：appender 抛异常时业务返回值照常返回")
    void appenderFailureDoesNotBreakBusiness() throws Throwable {
        doThrow(new IllegalStateException("数据库挂了")).when(appender).append(any());
        ProceedingJoinPoint joinPoint = joinPointWith(
                new Object[]{9L, new LoginRequest("alice", "User@123")});
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = aspect.record(joinPoint, auditLogOf());

        assertEquals("ok", result, "审计是旁路能力，坏了不能连累主流程");
    }

    /* ---------------- 测试脚手架 ---------------- */

    private OperationLogEntry captureEntry() {
        ArgumentCaptor<OperationLogEntry> captor = ArgumentCaptor.forClass(OperationLogEntry.class);
        verify(appender).append(captor.capture());
        return captor.getValue();
    }

    private AuditLog auditLogOf() throws NoSuchMethodException {
        Method method = SampleController.class.getMethod("action", Long.class, LoginRequest.class);
        return method.getAnnotation(AuditLog.class);
    }

    private ProceedingJoinPoint joinPointWith(Object[] args) throws NoSuchMethodException {
        Method method = SampleController.class.getMethod("action", Long.class, LoginRequest.class);
        return mockJoinPoint(method, new String[]{"id", "body"}, args);
    }

    /**
     * 只桩 {@code getSignature / getArgs}，不桩 {@code proceed()}。
     *
     * <p>让每个用例自己对 {@code proceed()} 做一次桩（返回值或异常）：
     * 若在这里先桩一次再在用例里覆盖，Mockito 的严格模式会把前一次判为无用桩，
     * 测试就会因"脚手架"而不是因业务逻辑失败。
     */
    private ProceedingJoinPoint mockJoinPoint(Method method, String[] parameterNames,
                                              Object[] args) {
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);
        when(signature.getParameterNames()).thenReturn(parameterNames);

        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(args);
        return joinPoint;
    }

    /** 用作反射样本，不参与实际调用。 */
    static class SampleController {

        @AuditLog(module = "日记", action = "编辑日记")
        public String action(@PathVariable("id") Long id, @RequestBody LoginRequest body) {
            return "ok";
        }

        @AuditLog(module = "日记", action = "新建日记")
        public String longAction(@RequestBody LongBody body) {
            return "ok";
        }
    }

    record LongBody(String content) {
    }
}
