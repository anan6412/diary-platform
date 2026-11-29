package com.daytrace.application.service;

import com.daytrace.application.config.LoginProperties;
import com.daytrace.domain.model.User;
import com.daytrace.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 登录失败计数记录器。
 *
 * <p>单独成类并使用 {@code REQUIRES_NEW} 传播，是踩过坑之后的设计：
 * 登录失败最终要抛 {@code BusinessException}，若计数写入与抛异常处在同一个事务里，
 * 异常会把计数一起回滚——结果是「连续失败 5 次锁定」永远不触发，
 * 因为数据库里的 {@code failed_login_count} 永远是 0。
 *
 * <p>必须放在独立的 Bean 里：Spring 的 {@code @Transactional} 基于代理，
 * 同一个类内部的自调用不会经过代理，注解会静默失效。这是另一个常见陷阱。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginAttemptRecorder {

    private final UserRepository userRepository;
    private final LoginProperties loginProperties;

    /**
     * 记录一次登录失败（新事务，提交后不受调用方回滚影响）。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void recordFailure(User user) {
        User afterFailure = user.onLoginFailure(
                loginProperties.maxFailedAttempts(), loginProperties.lockMinutes());
        userRepository.save(afterFailure);

        if (afterFailure.isLocked()) {
            log.warn("账号已锁定：id={}, username={}, 解锁时间={}",
                    afterFailure.getId(), afterFailure.getUsername(), afterFailure.getLockedUntil());
        } else {
            log.warn("登录失败：username={}，连续第 {} 次",
                    user.getUsername(), afterFailure.getFailedLoginCount());
        }
    }
}
