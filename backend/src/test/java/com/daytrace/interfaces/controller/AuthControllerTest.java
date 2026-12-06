package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.LoginResult;
import com.daytrace.application.dto.MeVO;
import com.daytrace.application.dto.TokenPair;
import com.daytrace.application.dto.UserVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.AuthApplicationService;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.advice.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证接口层测试。
 *
 * <p>这一层要守住的是"错误不能穿帮"：登录失败返回 401 / 40101 且文案统一，
 * 注册重名返回 409 / 40901，参数格式错误返回 400 / 40000 —— 前端靠业务码分支，
 * 一旦这里换成 500 或裸异常，前端所有提示都会失效。
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthApplicationService authApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authApplicationService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("POST /api/auth/login：返回双令牌与当前用户权限")
    void loginReturnsTokens() throws Exception {
        when(authApplicationService.login(any())).thenReturn(new LoginResult(
                TokenPair.of("access-token", "refresh-token", 7200),
                new MeVO(1L, "alice", "alice@example.com", "Alice",
                        List.of("USER"), List.of("diary:create"))));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"User@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token.accessToken").value("access-token"))
                .andExpect(jsonPath("$.data.token.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.user.permissions[0]").value("diary:create"));
    }

    @Test
    @DisplayName("POST /api/auth/login：密码错误统一 401 / 40101，不区分用户是否存在")
    void loginFailureIsUniform() throws Exception {
        when(authApplicationService.login(any())).thenThrow(new BusinessException(ErrorCode.BAD_CREDENTIALS));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ghost\",\"password\":\"whatever\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    @DisplayName("POST /api/auth/login：用户名为空在 DTO 层就被拦下，不进业务")
    void loginRejectsBlankUsername() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"  \",\"password\":\"User@123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertTrue(body.contains("用户名不能为空"), "实际响应：" + body);
        verify(authApplicationService, never()).login(any());
    }

    @Test
    @DisplayName("POST /api/auth/register：用户名重复返回 409 / 40901")
    void registerRejectsDuplicateUsername() throws Exception {
        when(authApplicationService.register(any())).thenThrow(new BusinessException(ErrorCode.USERNAME_EXISTS));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","email":"alice@example.com",
                                 "password":"User@123","nickname":"小满"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901));
    }

    @Test
    @DisplayName("POST /api/auth/register：密码强度不足由注解拦下，400 / 40000")
    void registerRejectsWeakPassword() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"12345678\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        verify(authApplicationService, never()).register(any());
    }

    @Test
    @DisplayName("POST /api/auth/register：注册成功返回用户视图，不含密码字段")
    void registerReturnsUserWithoutSecrets() throws Exception {
        when(authApplicationService.register(any())).thenReturn(
                new UserVO(7L, "alice", "alice@example.com", "小满", "ACTIVE", List.of("USER")));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","email":"alice@example.com",
                                 "password":"User@123","nickname":"小满"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(7))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/auth/logout：把当前登录身份交给应用服务拉黑令牌")
    void logoutPassesPrincipal() throws Exception {
        LoginUser loginUser = new LoginUser(1L, "alice", List.of("USER"), List.of(), "jti-now", 0L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));

        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(authApplicationService).logout(loginUser);
    }
}
