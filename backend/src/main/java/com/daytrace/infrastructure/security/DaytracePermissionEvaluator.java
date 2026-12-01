package com.daytrace.infrastructure.security;

import com.daytrace.application.port.ResourceOwnershipChecker;
import com.daytrace.application.query.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.Collection;

/**
 * 自定义权限判定器，供 {@code @PreAuthorize("hasPermission(...)")} 使用。
 *
 * <p><b>为什么不用现成的 {@code hasAuthority('user:manage')}</b>：它只能表达"这个人有没有某个权限码"，
 * 表达不了"这条数据是不是他的"。而后者恰恰是越权漏洞的主要来源——只要把 URL 里的
 * {@code /diaries/1} 改成 {@code /diaries/2}，就能改别人的日记。所以这里扩展出两种用法：
 *
 * <pre>
 * // 能力级：这个功能能不能用
 * &#64;PreAuthorize("hasPermission(null, 'user:list')")
 *
 * // 资源级：这条数据能不能动（权限码 + 归属，两个都必须成立）
 * &#64;PreAuthorize("hasPermission(#id, 'diary', 'update:own')")
 * </pre>
 *
 * <p><b>两种写法的取舍</b>：以 {@code :own} 结尾的权限码表示"只能操作自己的数据"。
 * 传了具体资源时（三参数带对象、或四参数带 ID），必须通过归属校验；
 * 传 {@code null} 时只做能力判定——用于列表类接口，此时还没有具体资源可判，
 * 但服务层在拿到实体之后仍要再判一次归属，两道防线不能省任何一道。
 *
 * <p>判定结果一律"默认拒绝"：认证为空、令牌里没有对应权限码、资源类型未注册，
 * 全部返回 {@code false}。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DaytracePermissionEvaluator implements PermissionEvaluator {

    private static final String SEPARATOR = ":";
    private static final String OWN_SUFFIX = ":own";

    private final ResourceOwnershipChecker ownershipChecker;

    @Override
    public boolean hasPermission(Authentication authentication, Object targetDomainObject, Object permission) {
        LoginUser user = currentUser(authentication);
        String code = toCode(permission);
        if (user == null || code == null) {
            return false;
        }
        if (!hasCode(authentication, user, code)) {
            log.debug("权限拒绝：userId={} 缺少权限码 {}", user.id(), code);
            return false;
        }
        if (!code.endsWith(OWN_SUFFIX) || targetDomainObject == null) {
            return true;
        }

        Long resourceId = toLong(targetDomainObject);
        String resourceType = resourceTypeOf(code);
        boolean owned = resourceId != null && ownershipChecker.isOwnedBy(resourceType, resourceId, user.id());
        if (!owned) {
            log.debug("归属拒绝：userId={} 不是 {}#{} 的所有者", user.id(), resourceType, resourceId);
        }
        return owned;
    }

    @Override
    public boolean hasPermission(Authentication authentication, Serializable targetId,
                                 String targetType, Object permission) {
        LoginUser user = currentUser(authentication);
        String action = toCode(permission);
        if (user == null || targetType == null || action == null) {
            return false;
        }

        String code = targetType + SEPARATOR + action;
        if (!hasCode(authentication, user, code)) {
            log.debug("权限拒绝：userId={} 缺少权限码 {}", user.id(), code);
            return false;
        }
        if (!action.endsWith(OWN_SUFFIX)) {
            return true;
        }

        Long resourceId = toLong(targetId);
        return resourceId != null && ownershipChecker.isOwnedBy(targetType, resourceId, user.id());
    }

    /**
     * 取当前登录用户。用 principal 的类型判断而不是 {@code isAuthenticated()}：
     * 匿名令牌的 {@code isAuthenticated()} 也返回 {@code true}，只靠它会把游客当成已登录。
     */
    private static LoginUser currentUser(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof LoginUser loginUser ? loginUser : null;
    }

    /**
     * 双重来源判定：令牌里的权限快照（principal）与 Spring Security 的 authorities。
     *
     * <p>两者本应一致（过滤器同时写了），保留两条路是为了让这个判定器在单元测试里
     * 可以只构造其中一种，不必拼一个完整的 Authentication。
     */
    private static boolean hasCode(Authentication authentication, LoginUser user, String code) {
        if (user.hasPermission(code)) {
            return true;
        }
        Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();
        return authorities != null && authorities.stream().anyMatch(a -> code.equals(a.getAuthority()));
    }

    private static String toCode(Object permission) {
        if (permission == null) {
            return null;
        }
        String code = String.valueOf(permission).trim();
        return code.isEmpty() ? null : code;
    }

    /** {@code diary:update:own} → {@code diary}。 */
    private static String resourceTypeOf(String code) {
        int index = code.indexOf(SEPARATOR);
        return index <= 0 ? code : code.substring(0, index);
    }

    private static Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
