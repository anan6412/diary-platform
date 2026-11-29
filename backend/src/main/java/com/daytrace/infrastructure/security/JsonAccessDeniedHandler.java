package com.daytrace.infrastructure.security;

import com.daytrace.domain.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 已认证但权限不足时的响应：403 + 统一响应体。
 *
 * <p>必须与 401 严格区分：401 表示"你还没登录"，前端跳登录页；403 表示"你登录了但不该看这个"，
 * 前端应当提示无权访问并留在原地。混用会导致被踢回登录页的诡异体验。
 */
@Component
@RequiredArgsConstructor
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    private final JsonResponseWriter responseWriter;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        responseWriter.write(response, ErrorCode.FORBIDDEN);
    }
}
