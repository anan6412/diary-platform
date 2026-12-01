package com.daytrace.infrastructure.security;

import com.daytrace.application.port.ResourceOwnershipChecker;
import com.daytrace.application.query.LoginUser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 权限判定器测试。
 *
 * <p>这组用例的重点不是"有权限就放行"，而是"该拦的都拦住了"：
 * 缺权限码、资源不属于自己、资源 ID 非法、未登录，任何一条漏掉都是越权漏洞。
 */
class DaytracePermissionEvaluatorTest {

    private static final LoginUser ALICE = new LoginUser(
            7L, "alice", List.of("USER"),
            List.of("diary:create", "diary:read:own", "diary:update:own"),
            "jti-alice", 1000L);

    /** 记录归属校验被调用了几次，用来验证"没有权限码时根本不该去查库"。 */
    private final AtomicInteger ownershipCalls = new AtomicInteger();

    private final ResourceOwnershipChecker checker = new ResourceOwnershipChecker() {
        @Override
        public boolean isOwnedBy(String resourceType, Long resourceId, Long userId) {
            ownershipCalls.incrementAndGet();
            return "diary".equals(resourceType) && Set.of(42L, 43L).contains(resourceId) && Long.valueOf(7L).equals(userId);
        }
    };

    private final DaytracePermissionEvaluator evaluator = new DaytracePermissionEvaluator(checker);

    private static Authentication authenticated(LoginUser user) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        user.permissions().forEach(code -> authorities.add(new SimpleGrantedAuthority(code)));
        return new UsernamePasswordAuthenticationToken(user, null, authorities);
    }

    /* ---------------- 能力级判定 ---------------- */

    @Test
    @DisplayName("能力级：缺少权限码应拒绝")
    void capability_should_deny_when_code_missing() {
        assertFalse(evaluator.hasPermission(authenticated(ALICE), null, "user:manage"));
        assertFalse(evaluator.hasPermission(authenticated(ALICE), null, "diary:audit"));
    }

    @Test
    @DisplayName("能力级：拥有权限码应放行")
    void capability_should_allow_when_code_present() {
        assertTrue(evaluator.hasPermission(authenticated(ALICE), null, "diary:create"));
    }

    @Test
    @DisplayName("未登录与匿名令牌都应拒绝")
    void should_deny_without_authentication() {
        assertFalse(evaluator.hasPermission(null, null, "diary:create"));

        Authentication anonymous = new AnonymousAuthenticationToken(
                "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));
        assertFalse(evaluator.hasPermission(anonymous, null, "diary:create"));
    }

    @Test
    @DisplayName("权限码为空应拒绝")
    void should_deny_when_permission_blank() {
        assertFalse(evaluator.hasPermission(authenticated(ALICE), null, null));
        assertFalse(evaluator.hasPermission(authenticated(ALICE), null, "   "));
    }

    /* ---------------- 资源级判定 ---------------- */

    @Test
    @DisplayName("资源级：:own 权限码 + 自己的资源应放行")
    void own_resource_should_be_allowed() {
        assertTrue(evaluator.hasPermission(authenticated(ALICE), 42L, "diary:update:own"));
        assertEquals(1, ownershipCalls.get());
    }

    @Test
    @DisplayName("资源级：:own 权限码 + 别人的资源应拒绝")
    void others_resource_should_be_denied() {
        assertFalse(evaluator.hasPermission(authenticated(ALICE), 99L, "diary:update:own"));
    }

    @Test
    @DisplayName("资源级：缺权限码时不该去查归属（省一次数据库查询）")
    void should_not_check_ownership_when_code_missing() {
        assertFalse(evaluator.hasPermission(authenticated(ALICE), 42L, "diary:delete:own"));
        assertEquals(0, ownershipCalls.get());
    }

    @Test
    @DisplayName("资源级：不带 :own 的权限码不校验归属")
    void non_own_code_should_skip_ownership() {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                new LoginUser(1L, "root", List.of("ADMIN"), List.of("diary:read:all"), "jti", 1L),
                null, List.of(new SimpleGrantedAuthority("diary:read:all")));
        assertTrue(evaluator.hasPermission(auth, 99L, "diary:read:all"));
        assertEquals(0, ownershipCalls.get());
    }

    @Test
    @DisplayName("资源 ID 非数字应拒绝，不抛异常")
    void non_numeric_target_should_be_denied() {
        assertFalse(evaluator.hasPermission(authenticated(ALICE), "not-a-number", "diary:update:own"));
    }

    /* ---------------- 四参数形式（推荐写法） ---------------- */

    @Test
    @DisplayName("四参数：自己资源的 update:own 应放行")
    void four_args_should_allow_own_resource() {
        assertTrue(evaluator.hasPermission(authenticated(ALICE), 42L, "diary", "update:own"));
    }

    @Test
    @DisplayName("四参数：别人资源应拒绝")
    void four_args_should_deny_others_resource() {
        assertFalse(evaluator.hasPermission(authenticated(ALICE), 99L, "diary", "update:own"));
    }

    @Test
    @DisplayName("四参数：非 :own 动作只判能力，不查归属")
    void four_args_non_own_should_only_check_capability() {
        assertTrue(evaluator.hasPermission(authenticated(ALICE), 99L, "diary", "create"));
        assertEquals(0, ownershipCalls.get());
    }
}
