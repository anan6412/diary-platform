package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.model.User;
import com.daytrace.domain.model.UserStatus;
import com.daytrace.domain.repository.UserRepository;
import com.daytrace.infrastructure.persistence.mapper.SysPermissionMapper;
import com.daytrace.infrastructure.persistence.mapper.SysRoleMapper;
import com.daytrace.infrastructure.persistence.mapper.SysUserMapper;
import com.daytrace.infrastructure.persistence.mapper.SysUserRoleMapper;
import com.daytrace.infrastructure.persistence.po.SysRolePO;
import com.daytrace.infrastructure.persistence.po.SysUserPO;
import com.daytrace.infrastructure.persistence.po.SysUserRolePO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 用户仓储的 MyBatis-Plus 实现。
 *
 * <p>职责单一：把 {@code sys_user} 的行翻译成 {@link User}，以及反向落库。
 * 这里不出现任何业务判断（能不能注册、能不能登录由领域层和应用层决定）。
 */
@Repository
@RequiredArgsConstructor
public class UserRepositoryImpl implements UserRepository {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Override
    public Optional<User> findById(Long id) {
        return Optional.ofNullable(userMapper.selectById(id)).map(UserRepositoryImpl::toDomain);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        SysUserPO po = userMapper.selectOne(
                Wrappers.<SysUserPO>lambdaQuery().eq(SysUserPO::getUsername, username));
        return Optional.ofNullable(po).map(UserRepositoryImpl::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        SysUserPO po = userMapper.selectOne(
                Wrappers.<SysUserPO>lambdaQuery().eq(SysUserPO::getEmail, email));
        return Optional.ofNullable(po).map(UserRepositoryImpl::toDomain);
    }

    @Override
    public boolean existsByUsername(String username) {
        return userMapper.countByUsernameIgnoreDeleted(username) > 0;
    }

    @Override
    public boolean existsByEmail(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        return userMapper.countByEmailIgnoreDeleted(email) > 0;
    }

    @Override
    public User save(User user) {
        if (user.getId() == null) {
            return insert(user);
        }
        return update(user);
    }

    private User insert(User user) {
        SysUserPO po = toPO(user);
        try {
            userMapper.insert(po);
        } catch (DuplicateKeyException e) {
            // 先查后插存在并发窗口，唯一索引才是最终裁决者。这里把数据库报错翻译成业务语义，
            // 避免 500 直接暴露给前端。
            throw new BusinessException(ErrorCode.USERNAME_EXISTS, "用户名或邮箱已被占用");
        }
        return User.restore(po.getId(), user.getUsername(), user.getEmail(), user.getPasswordHash(),
                user.getNickname(), user.getStatus(), user.getFailedLoginCount(),
                user.getLockedUntil(), user.getTokenVersion());
    }

    private User update(User user) {
        // 用显式 set 而不是 updateById：updateById 默认跳过 null 字段，
        // 会导致"解锁"（lockedUntil 置空）永远写不进数据库。
        userMapper.update(null, Wrappers.<SysUserPO>lambdaUpdate()
                .eq(SysUserPO::getId, user.getId())
                .set(SysUserPO::getEmail, user.getEmail())
                .set(SysUserPO::getNickname, user.getNickname())
                .set(SysUserPO::getStatus, user.getStatus().getCode())
                .set(SysUserPO::getFailedLoginCount, user.getFailedLoginCount())
                .set(SysUserPO::getLockedUntil, user.getLockedUntil())
                .set(SysUserPO::getTokenVersion, user.getTokenVersion())
                .set(SysUserPO::getPasswordHash, user.getPasswordHash()));
        return user;
    }

    @Override
    public void deleteById(Long id) {
        if (id != null) {
            // @TableLogic：实际执行 UPDATE deleted = 1，账号记录仍在库里，
            // 日记与审计日志里的 user_id 依然能追溯到一个具体的人
            userMapper.deleteById(id);
        }
    }

    @Override
    public void updateLastLoginAt(Long userId, LocalDateTime at) {        userMapper.update(null, Wrappers.<SysUserPO>lambdaUpdate()
                .eq(SysUserPO::getId, userId)
                .set(SysUserPO::getLastLoginAt, at));
    }

    @Override
    public void assignRoles(Long userId, List<Long> roleIds) {
        userRoleMapper.delete(Wrappers.<SysUserRolePO>lambdaQuery()
                .eq(SysUserRolePO::getUserId, userId));
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        roleIds.stream().distinct()
                .map(roleId -> SysUserRolePO.of(userId, roleId))
                .forEach(userRoleMapper::insert);
    }

    @Override
    public List<Role> findRolesByUserId(Long userId) {
        List<Long> roleIds = userRoleMapper.selectList(Wrappers.<SysUserRolePO>lambdaQuery()
                        .eq(SysUserRolePO::getUserId, userId))
                .stream().map(SysUserRolePO::getRoleId).toList();
        if (roleIds.isEmpty()) {
            return Collections.emptyList();
        }
        return roleMapper.selectBatchIds(roleIds).stream()
                .map(UserRepositoryImpl::toDomain)
                .toList();
    }

    @Override
    public List<String> findRoleCodesByUserId(Long userId) {
        return roleMapper.selectRoleCodesByUserId(userId);
    }

    @Override
    public List<String> findPermissionCodesByUserId(Long userId) {
        return permissionMapper.selectCodesByUserId(userId);
    }

    @Override
    public List<Long> findUserIdsByRoleId(Long roleId) {
        return userRoleMapper.selectList(Wrappers.<SysUserRolePO>lambdaQuery()
                        .eq(SysUserRolePO::getRoleId, roleId))
                .stream().map(SysUserRolePO::getUserId).toList();
    }

    @Override
    public List<Long> bumpTokenVersionByRoleId(Long roleId) {
        List<Long> userIds = findUserIdsByRoleId(roleId);
        if (userIds.isEmpty()) {
            return userIds;
        }
        userMapper.bumpTokenVersionByUserIds(userIds);
        return userIds;
    }

    /* ---------------- 转换 ---------------- */

    private static SysUserPO toPO(User user) {
        SysUserPO po = new SysUserPO();
        po.setId(user.getId());
        po.setUsername(user.getUsername());
        po.setEmail(user.getEmail());
        po.setPasswordHash(user.getPasswordHash());
        po.setNickname(user.getNickname());
        po.setStatus(user.getStatus().getCode());
        po.setFailedLoginCount(user.getFailedLoginCount());
        po.setLockedUntil(user.getLockedUntil());
        po.setTokenVersion(user.getTokenVersion());
        return po;
    }

    private static User toDomain(SysUserPO po) {
        return User.restore(po.getId(), po.getUsername(), po.getEmail(), po.getPasswordHash(),
                po.getNickname(), UserStatus.of(po.getStatus()),
                po.getFailedLoginCount() == null ? 0 : po.getFailedLoginCount(),
                po.getLockedUntil(),
                po.getTokenVersion() == null ? 0 : po.getTokenVersion());
    }

    private static Role toDomain(SysRolePO po) {
        return new Role(po.getId(), po.getCode(), po.getName(),
                po.getBuiltIn() != null && po.getBuiltIn() == 1);
    }
}
