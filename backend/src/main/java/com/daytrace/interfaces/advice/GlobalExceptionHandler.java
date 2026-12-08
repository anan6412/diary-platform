package com.daytrace.interfaces.advice;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.dto.R;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理。
 *
 * <p>两条原则：
 * <ol>
 *   <li>对外只暴露「能指导用户下一步怎么做」的信息，绝不含堆栈、SQL、类名；</li>
 *   <li>5xx 一律记 error 日志带堆栈，4xx 只记 warn 一行——否则日志里全是用户输错密码的噪音。</li>
 * </ol>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：错误码里自带 HTTP 状态，直接映射。 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<R<Void>> handleBusiness(BusinessException e) {
        ErrorCode code = e.getErrorCode();
        log.warn("业务异常 code={} message={}", code.getCode(), e.getMessage());
        return ResponseEntity.status(code.getHttpStatus())
                .body(R.fail(code.getCode(), e.getMessage()));
    }

    /** {@code @RequestBody @Valid} 校验失败：把所有字段错误一次性返回，前端可逐项高亮。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<Void>> handleInvalidBody(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .distinct()
                .collect(Collectors.joining("；"));
        return badRequest(detail.isBlank() ? "参数校验失败" : detail);
    }

    /** 表单绑定失败（非 JSON 请求体）。 */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<R<Void>> handleBind(BindException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .distinct()
                .collect(Collectors.joining("；"));
        return badRequest(detail.isBlank() ? "参数绑定失败" : detail);
    }

    /** {@code @RequestParam} / {@code @PathVariable} 上的约束校验失败。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<R<Void>> handleConstraint(ConstraintViolationException e) {
        String detail = e.getConstraintViolations().stream()
                .map(v -> v.getMessage())
                .distinct()
                .collect(Collectors.joining("；"));
        return badRequest(detail.isBlank() ? "参数校验失败" : detail);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<R<Void>> handleMissingParam(MissingServletRequestParameterException e) {
        return badRequest("缺少必填参数：" + e.getParameterName());
    }

    /**
     * 查询参数 / 路径变量的类型转换失败，例如 {@code ?days=abc}、{@code /diaries/xyz}。
     *
     * <p>这一类原来会落到兜底处理器，客户端拿到 500 —— 端点本身没坏，是调用方传错了，
     * 500 会让前端误判成"服务挂了"并触发重试，日志里也跟着多一条带堆栈的 error。
     * 回 400 才是正确的语义：告诉调用方参数格式不对，别重试。
     *
     * <p>只回参数名，不回具体的转换异常信息：后者会把内部类型（Long/Integer）暴露出去。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<R<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return badRequest("参数 " + e.getName() + " 的格式不正确");
    }

    /** JSON 语法错误或类型不匹配（例如把字符串塞进数字字段）。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<R<Void>> handleUnreadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败：{}", e.getMostSpecificCause().getMessage());
        return badRequest("请求体格式不正确");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<R<Void>> handleMethod(HttpRequestMethodNotSupportedException e) {
        ErrorCode code = ErrorCode.METHOD_NOT_ALLOWED;
        return ResponseEntity.status(code.getHttpStatus()).body(R.fail(code.getCode(), code.getMessage()));
    }

    /** 静态资源 / 不存在的路径。Spring 6.1 起由 NoResourceFoundException 表示。 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<R<Void>> handleNoResource(NoResourceFoundException e) {
        ErrorCode code = ErrorCode.NOT_FOUND;
        return ResponseEntity.status(code.getHttpStatus())
                .body(R.fail(code.getCode(), "接口不存在：" + e.getResourcePath()));
    }

    /**
     * 方法级权限不足。
     *
     * <p>过滤器链里抛出的 {@code AccessDeniedException} 走 {@code AccessDeniedHandler}；
     * 这里兜的是 {@code @PreAuthorize} 在 Controller 方法上抛出的那一类。
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<R<Void>> handleAccessDenied(AccessDeniedException e) {
        ErrorCode code = ErrorCode.FORBIDDEN;
        log.warn("权限不足：{}", e.getMessage());
        return ResponseEntity.status(code.getHttpStatus()).body(R.fail(code.getCode(), code.getMessage()));
    }

    /** 兜底：任何未预期的异常都不把细节回传给客户端。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleUnexpected(Exception e) {
        log.error("未处理异常", e);
        ErrorCode code = ErrorCode.INTERNAL_ERROR;
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(R.fail(code.getCode(), code.getMessage()));
    }

    private static ResponseEntity<R<Void>> badRequest(String message) {
        return ResponseEntity.badRequest().body(R.fail(ErrorCode.VALIDATION_ERROR.getCode(), message));
    }
}
