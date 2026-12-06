package com.daytrace.application.service;

import com.daytrace.application.config.LoginProperties;
import com.daytrace.domain.model.User;
import com.daytrace.domain.model.UserStatus;
import com.daytrace.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

/**
 * 登录失败计数测试。
 *
 * <p>这个类存在的唯一理由是修过一个 bug：失败计数与"抛异常"在同一个事务里，
 * 异常一抛计数就被回滚，导致「连续 5 次锁定」永远不触发。所以这里断言的是
 * <b>计数真的被加上去了</b>、<b>到阈值真的锁了</b>，而不是有没有调用 save。
 */
@ExtendWith(MockitoExtension.class)
class LoginAttemptRecorderTest {

    private static final int MAX_ATTEMPTS = 5;
    private static final int LOCK_MINUTES = 15;

    @Mock
    private UserRepository userRepository;

    private LoginAttemptRecorder recorder;

    @BeforeEach
    void setUp() {
        recorder = new LoginAttemptRecorder(userRepository, new LoginProperties(MAX_ATTEMPTS, LOCK_MINUTES));
    }

    @Test
    @DisplayName("失败一次：计数 +1，尚未锁定")
    void recordsSingleFailure() {
        recorder.recordFailure(userWithFailures(0));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertEquals(1, saved.getValue().getFailedLoginCount());
        assertFalse(saved.getValue().isLocked());
    }

    @Test
    @DisplayName("到达阈值：锁定账号并把计数清零，为解锁后重新计数做准备")
    void locksAtThreshold() {
        recorder.recordFailure(userWithFailures(MAX_ATTEMPTS - 1));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertTrue(saved.getValue().isLocked());
        assertEquals(0, saved.getValue().getFailedLoginCount());
        assertTrue(saved.getValue().getLockedUntil().isAfter(java.time.LocalDateTime.now()));
    }

    @Test
    @DisplayName("未到阈值不锁定")
    void doesNotLockBelowThreshold() {
        recorder.recordFailure(userWithFailures(MAX_ATTEMPTS - 2));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertEquals(MAX_ATTEMPTS - 1, saved.getValue().getFailedLoginCount());
        assertFalse(saved.getValue().isLocked());
    }

    private static User userWithFailures(int failures) {
        return User.restore(7L, "alice", "alice@example.com", "$2b$10$hash", "Alice",
                UserStatus.ACTIVE, failures, null, 0);
    }
}
