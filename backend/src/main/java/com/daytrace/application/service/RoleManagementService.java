package com.daytrace.application.service;

import com.daytrace.application.dto.PermissionVO;
import com.daytrace.application.dto.RoleVO;
import com.daytrace.application.port.SessionInvalidator;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Permission;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.repository.PermissionRepository;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 角色与权限管理用例。
 *
 * <p>核心是一句话：<b>改权限不是改一行配置，而是一次"会话批量失效"事件</b>。
 * 权限码在登录时被写进令牌，之后每个请求的鉴权只看令牌。若只改库不动令牌版本，
 * 被收回权限的人会一直拥有权限，直到令牌自然过期（最长 2 小时）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleManagementService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final SessionInvalidator sessionInvalidator;

    @Transactional(readOnly = true)
    public List<RoleVO> listRoles() {
        List<Role> roles = roleRepository.findAll();
        var permissionIds = roleRepository.findPermissionIdsByRoleIds(
                roles.stream().map(Role::id).toList());
        return roles.stream()
                .map(role -> RoleVO.of(role, permissionIds.getOrDefault(role.id(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PermissionVO> listPermissions() {
        return permissionRepository.findAll().stream().map(PermissionVO::of).toList();
    }

    /**
     * 重设某个角色的权限集。
     *
     * <p>两处刻意设计：
     * <ol>
     *   <li><b>ADMIN 角色的权限不可改</b>。它是"最后兜底"的权限来源，一旦被误删
     *       {@code role:manage}，就再也没人能改回来了，只能进数据库手写 SQL；</li>
     *   <li><b>改动后批量失效该角色所有用户的令牌</b>。这是唯一能让"权限收回"
     *       真正生效的做法，也是本模块最值得在答辩里展开讲的一点。</li>
     * </ol>
     */
    @Transactional(rollbackFor = Exception.class)
    public RoleVO replacePermissions(Long operatorId, Long roleId, List<Long> permissionIds) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));

        if (role.isAdmin()) {
            throw new BusinessException(ErrorCode.BUILT_IN_ROLE_PROTECTED,
                    "超级管理员的权限集是系统兜底，不允许修改");
        }

        List<Long> requested = permissionIds == null ? List.of() : permissionIds.stream()
                .filter(Objects::nonNull).distinct().toList();
        Set<Long> knownIds = permissionRepository.findAll().stream()
                .map(Permission::id).collect(java.util.stream.Collectors.toSet());
        for (Long permissionId : requested) {
            if (!knownIds.contains(permissionId)) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "权限点不存在：" + permissionId);
            }
        }

        roleRepository.replacePermissions(roleId, requested);

        List<Long> affectedUsers = userRepository.bumpTokenVersionByRoleId(roleId);
        affectedUsers.forEach(sessionInvalidator::invalidateAll);

        log.info("角色权限重设：role={}, permissions={} 项, 影响用户 {} 人, operatorId={}",
                role.code(), requested.size(), affectedUsers.size(), operatorId);
        return RoleVO.of(role, roleRepository.findPermissionIdsByRoleId(roleId));
    }
}
