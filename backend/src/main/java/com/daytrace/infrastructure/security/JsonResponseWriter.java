package com.daytrace.infrastructure.security;

import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.dto.R;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 把统一响应体写进 Servlet 响应。
 *
 * <p>Spring Security 的 401/403 发生在 DispatcherServlet 之前，{@code @RestControllerAdvice}
 * 拦不到，必须自己往 {@code HttpServletResponse} 里写。抽成一个组件，是为了让 401 和 403
 * 的输出格式与业务接口完全一致——前端只需要一套解析逻辑。
 */
@Component
@RequiredArgsConstructor
public class JsonResponseWriter {

    private final ObjectMapper objectMapper;

    public void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        write(response, errorCode, errorCode.getMessage());
    }

    public void write(HttpServletResponse response, ErrorCode errorCode, String message) throws IOException {
        response.setStatus(errorCode.getHttpStatus());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), R.fail(errorCode.getCode(), message));
    }
}
