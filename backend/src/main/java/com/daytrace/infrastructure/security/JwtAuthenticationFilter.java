package com.daytrace.infrastructure.security;

import com.daytrace.application.query.LoginUser;
import com.daytrace.application.port.ParsedToken;
import com.daytrace.domain.exception.BusinessException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * JWT 认证过滤器。
 *
 * <p>执行位置在 {@code UsernamePasswordAuthenticationFilter} 之前，职责只有一个：
 * 如果请求带了合法令牌，就往 {@code SecurityContext} 里放认证信息；否则什么都不做，
 * 交给后续的授权规则去拒绝。
 *
 * <p><b>刻意不做的事</b>：令牌不合法时直接抛 401。因为放行后由
 * {@code JsonAuthenticationEntryPoint} 统一输出，错误格式才能和其他接口保持一致；
 * 若在这里直接写响应，等于把响应逻辑复制了一份。
 *
 * <p>权限同时注册两种形式：{@code diary:audit}（用于 {@code hasAuthority}）和
 * {@code ROLE_REVIEWER}（用于 {@code hasRole}），避免后续写注解时还要转换。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String HEADER_AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider tokenProvider;
    private final TokenBlacklist tokenBlacklist;
    private final TokenVersionCache tokenVersionCache;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                ParsedToken parsed = tokenProvider.parse(token);
                // 刷新令牌不能用来访问业务接口，否则"短期访问令牌"的意义就没了
                if (!parsed.refreshToken() && isStillValid(parsed)) {
                    authenticate(request, parsed);
                }
            } catch (BusinessException e) {
                log.debug("令牌校验未通过 {} {}：{}", request.getMethod(), request.getRequestURI(), e.getMessage());
            }
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 签名之外的二次校验：黑名单（主动登出）与令牌版本（被动失效）。
     */
    private boolean isStillValid(ParsedToken parsed) {
        if (tokenBlacklist.isRevoked(parsed.jti())) {
            log.debug("令牌已被登出作废：jti={}", parsed.jti());
            return false;
        }
        int currentVersion = tokenVersionCache.currentVersion(parsed.userId());
        if (currentVersion < 0) {
            log.debug("令牌对应的用户不存在：userId={}", parsed.userId());
            return false;
        }
        if (currentVersion != parsed.tokenVersion()) {
            log.debug("令牌版本已失效：userId={}, 令牌={}, 当前={}",
                    parsed.userId(), parsed.tokenVersion(), currentVersion);
            return false;
        }
        return true;
    }

    private void authenticate(HttpServletRequest request, ParsedToken parsed) {
        List<String> roles = parsed.roles();
        List<String> permissions = parsed.permissions();

        List<GrantedAuthority> authorities = new ArrayList<>(roles.size() + permissions.size());
        permissions.forEach(code -> authorities.add(new SimpleGrantedAuthority(code)));
        roles.forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));

        LoginUser principal = new LoginUser(
                parsed.userId(),
                parsed.username(),
                roles,
                permissions,
                parsed.jti(),
                Instant.now().getEpochSecond() + parsed.remainingSeconds());

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(principal, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(HEADER_AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }
}
