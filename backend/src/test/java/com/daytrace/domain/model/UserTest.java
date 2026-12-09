package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用户聚合根的领域规则测试。
 *
 * <p>不启动 Spring、不连数据库：领域模型不依赖任何框架，这本身就是分层是否干净的证明。
 */
class UserTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuv";

    private static User newUser() {
        return User.register("alice", "alice@example.com", HASH, null);
    }

    /* ---------------- 注册 ---------------- */

    @Test
    @DisplayName("注册：昵称为空时默认取用户名")
    void register_should_default_nickname_to_username() {
        User user = User.register("alice", null, HASH, "   ");
        assertEquals("alice", user.getNickname());
        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertEquals(0, user.getFailedLoginCount());
        assertEquals(0, user.getTokenVersion());
        assertNull(user.getId());
    }

    @Test
    @DisplayName("注册：用户名不合规应被拒绝")
    void register_should_reject_invalid_username() {
        assertThrows(BusinessException.class, () -> User.register("1abc", null, HASH, null));
        assertThrows(BusinessException.class, () -> User.register("ab", null, HASH, null));
        assertThrows(BusinessException.class, () -> User.register("bad-name", null, HASH, null));
        assertThrows(BusinessException.class, () -> User.register(null, null, HASH, null));
    }

    @Test
    @DisplayName("注册：邮箱格式非法应被拒绝，为空则允许")
    void register_should_validate_email() {
        assertThrows(BusinessException.class, () -> User.register("alice", "not-an-email", HASH, null));
        User user = User.register("alice", "  ", HASH, null);
        assertNull(user.getEmail());
    }

    @Test
    @DisplayName("注册：密码哈希为空应被拒绝")
    void register_should_reject_blank_password_hash() {
        assertThrows(BusinessException.class, () -> User.register("alice", null, "", null));
        assertThrows(BusinessException.class, () -> User.register("alice", null, null, null));
    }

    /* ---------------- 登录失败与锁定 ---------------- */

    @Test
    @DisplayName("登录失败：未达阈值只累加计数，不锁定")
    void onLoginFailure_should_count_without_locking() {
        User user = newUser().onLoginFailure(5, 15);
        assertEquals(1, user.getFailedLoginCount());
        assertFalse(user.isLocked());
        assertTrue(user.isLoginable());

        User twice = user.onLoginFailure(5, 15);
        assertEquals(2, twice.getFailedLoginCount());
        assertFalse(twice.isLocked());
    }

    @Test
    @DisplayName("登录失败：达到阈值应锁定并重置计数")
    void onLoginFailure_should_lock_at_threshold() {
        User user = newUser();
        for (int i = 0; i < 4; i++) {
            user = user.onLoginFailure(5, 15);
        }
        assertFalse(user.isLocked());

        user = user.onLoginFailure(5, 15);
        assertTrue(user.isLocked());
        // 计数归零：解锁后重新从 0 开始，不会一次失误就永久锁定
        assertEquals(0, user.getFailedLoginCount());
        assertFalse(user.isLoginable());
    }

    @Test
    @DisplayName("锁定：锁定时间已过则自动恢复可用")
    void isLocked_should_expire_by_time() {
        User expired = User.restore(10L, "bob", null, HASH, "bob", UserStatus.ACTIVE,
                0, LocalDateTime.now().minusMinutes(1), 0);
        assertFalse(expired.isLocked());
        assertTrue(expired.isLoginable());
    }

    @Test
    @DisplayName("登录成功：失败计数归零且锁定清除")
    void onLoginSuccess_should_clear_failure_state() {
        User locked = User.restore(10L, "bob", null, HASH, "bob", UserStatus.ACTIVE,
                3, LocalDateTime.now().plusMinutes(10), 0);
        User after = locked.onLoginSuccess();
        assertEquals(0, after.getFailedLoginCount());
        assertNull(after.getLockedUntil());
        assertFalse(after.isLocked());
    }

    /* ---------------- 状态与版本 ---------------- */

    @Test
    @DisplayName("禁用账号不可登录")
    void disabled_user_should_not_be_loginable() {
        User disabled = User.restore(10L, "carol", null, HASH, "carol", UserStatus.DISABLED,
                0, null, 0);
        assertTrue(disabled.isDisabled());
        assertFalse(disabled.isLoginable());
    }

    @Test
    @DisplayName("递增令牌版本应使旧令牌失效")
    void bumpTokenVersion_should_increment() {
        User user = newUser();
        User bumped = user.bumpTokenVersion();
        assertEquals(1, bumped.getTokenVersion());
        assertNotEquals(user.getTokenVersion(), bumped.getTokenVersion());
    }

    /* ---------------- 个人资料 ---------------- */

    @Test
    @DisplayName("改资料：昵称与邮箱都更新，用户名与令牌版本不变")
    void updateProfile_changesNicknameAndEmailOnly() {
        User user = newUser();

        User updated = user.updateProfile("  新昵称  ", "new@example.com");

        assertEquals("新昵称", updated.getNickname());
        assertEquals("new@example.com", updated.getEmail());
        // 用户名是登录凭据，也是审计日志里的人类可读标识，改资料不该碰它
        assertEquals(user.getUsername(), updated.getUsername());
        // 昵称与邮箱不进令牌，改了不该把所有人的会话都踢掉
        assertEquals(user.getTokenVersion(), updated.getTokenVersion());
    }

    @Test
    @DisplayName("改资料：昵称留空回落到用户名")
    void updateProfile_blankNicknameFallsBackToUsername() {
        User updated = newUser().updateProfile("   ", null);

        assertEquals("alice", updated.getNickname());
        assertNull(updated.getEmail());
    }

    @Test
    @DisplayName("改资料：邮箱格式错误被拒绝")
    void updateProfile_rejectsBadEmail() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> newUser().updateProfile("鲍勃", "not-an-email"));

        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
    }

    @Test
    @DisplayName("改资料：昵称超过 50 字被拒绝")
    void updateProfile_rejectsLongNickname() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> newUser().updateProfile("名".repeat(51), null));

        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
    }
}
