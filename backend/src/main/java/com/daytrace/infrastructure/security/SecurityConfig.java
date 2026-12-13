package com.daytrace.infrastructure.security;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Spring Security 配置。
 *
 * <p>关键决策：
 * <ul>
 *   <li><b>无状态</b>：{@code SessionCreationPolicy.STATELESS}，认证信息全部在 JWT 里，
 *       服务端不存 Session，天然支持水平扩展；</li>
 *   <li><b>关掉 csrf</b>：CSRF 攻击依赖浏览器自动携带 Cookie，而本项目的凭证在
 *       {@code Authorization} 头里，浏览器不会自动附加，因此不存在该攻击面；</li>
 *   <li><b>关掉 formLogin / httpBasic</b>：否则未认证请求会被重定向到登录页，
 *       前端拿到的是 302 而不是 401；</li>
 *   <li><b>白名单最小化</b>：只有注册、登录、刷新令牌和两个可用性校验放行。</li>
 * </ul>
 *
 * <p>授权分两道：URL 级只区分"登录 / 未登录"，细粒度权限一律走方法级
 * {@code @PreAuthorize}，由 {@link DaytracePermissionEvaluator} 判定。
 * 这样新增接口时，权限声明就跟在方法上方，不会出现"URL 规则写在一个配置文件里、
 * 谁也说不清这个接口到底要什么权限"的情况。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    /** 完全公开（无需令牌）的接口。 */
    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/username-available",
            "/api/auth/email-available",
            // WebSocket 握手必须放行到这里：浏览器的 WebSocket 构造器不允许自定义请求头，
            // 令牌只能放在 URL 查询串里，HTTP 层拿不到 Authorization。
            // 真正的鉴权在 WsHandshakeInterceptor 里做（签名 + 黑名单 + 令牌版本三道），
            // 握手不通过连接就建不起来 —— 所以"放行"并不等于"匿名可用"。
            "/ws/**"
    };

    /** 接口文档，仅开发期放行；上线时通过 profile 关掉 springdoc 即可失效。 */
    private static final String[] DOC_ENDPOINTS = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/webjars/**"
    };

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JsonAuthenticationEntryPoint authenticationEntryPoint;
    private final JsonAccessDeniedHandler accessDeniedHandler;

    /**
     * BCrypt 强度 10：约 60–80ms/次，能有效拖慢离线爆破，又不至于让登录明显变慢。
     * 强度每 +1 计算量翻倍，12 以上在低配机器上会让压测数据很难看。
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    /**
     * 把自定义 {@link DaytracePermissionEvaluator} 挂到方法级安全表达式上。
     *
     * <p>必须显式发布这个 Bean：{@code @EnableMethodSecurity} 默认创建的表达式处理器里，
     * {@code PermissionEvaluator} 是空的，此时 {@code hasPermission(...)} 一律返回 {@code false}
     * ——表现是所有接口都 403，且日志里看不出原因，是排查成本很高的一种配置错误。
     */
    @Bean
    static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
            DaytracePermissionEvaluator permissionEvaluator) {
        DefaultMethodSecurityExpressionHandler handler = new DefaultMethodSecurityExpressionHandler();
        handler.setPermissionEvaluator(permissionEvaluator);
        return handler;
    }

    /**
     * 阻止 Spring Boot 把 {@link JwtAuthenticationFilter} 自动注册成 Servlet 过滤器。
     *
     * <p>任何 {@code Filter} 类型的 Bean 都会被 Boot 塞进主过滤器链，于是这个过滤器
     * 会在 Security 链之外**再执行一遍**——表现是日志里每次请求都出现两次 token 解析。
     * 关掉自动注册后，它只按下面的 {@code addFilterBefore} 执行一次。
     */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(DOC_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());

        return http.build();
    }

    /**
     * 开发期允许 Vite 的 5173 直连（正常走代理其实不需要，但方便临时调试）。
     * 上线时应收敛为具体域名，不能用通配。
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of("http://localhost:*", "http://127.0.0.1:*"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Authorization"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
