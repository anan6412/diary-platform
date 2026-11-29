package com.daytrace.application.service;

import com.daytrace.application.command.RegisterCommand;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.model.User;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.domain.repository.UserRepository;
import com.daytrace.domain.service.PasswordHasher;
import com.daytrace.interfaces.dto.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 认证相关的应用服务。
 *
 * <p>应用层的定位：编排用例，不写业务规则。规则在 {@link User} 里，持久化在仓储里，
 * 这一层负责「先查重、再编码、然后创建、最后分配默认角色」的顺序与事务边界。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthApplicationService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordHasher passwordHasher;

    /**
     * 注册新用户。
     *
     * <p>先查重是为了给出友好提示（409 + 明确说哪个字段冲突）；真正的并发安全由
     * {@code uk_user_username} 唯一索引保证，仓储层会把 {@code DuplicateKeyException} 翻译成同样的 409。
     *
     * @return 新用户信息（不含任何凭证）
     */
    @Transactional(rollbackFor = Exception.class)
    public UserVO register(RegisterCommand command) {
        String username = trim(command.username());
        String email = trim(command.email());

        // 防御性检查：接口层有 @NotBlank，但应用服务可能被其他入口（后台导入、初始化脚本）调用，
        // 不能让 null 一路走到 User.register 才靠正则短路。
        if (username == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户名不能为空");
        }

        if (userRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        // 明文密码只在此处短暂存在：编码后立刻丢弃，不进任何日志。
        String passwordHash = passwordHasher.encode(command.password());
        User user = User.register(username, email, passwordHash, command.nickname());
        User saved = userRepository.save(user);

        Role defaultRole = roleRepository.findByCode(Role.USER)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR,
                        "系统缺少默认角色 USER，请先执行 data.sql 初始化"));
        userRepository.assignRoles(saved.getId(), List.of(defaultRole.id()));

        log.info("用户注册成功：id={}, username={}", saved.getId(), saved.getUsername());
        return UserVO.of(saved, List.of(defaultRole.code()));
    }

    /**
     * 用户名是否可用，供注册表单做实时提示。
     *
     * <p>只返回布尔值，不泄露"存在但已注销"这类信息。
     */
    @Transactional(readOnly = true)
    public boolean isUsernameAvailable(String username) {
        String value = trim(username);
        if (value == null || value.length() < 3) {
            return false;
        }
        return !userRepository.existsByUsername(value);
    }

    /**
     * 邮箱是否可用。
     */
    @Transactional(readOnly = true)
    public boolean isEmailAvailable(String email) {
        String value = trim(email);
        if (value == null) {
            return false;
        }
        return !userRepository.existsByEmail(value);
    }

    private static String trim(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
