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

    /**
     * 新建自定义角色。
     *
     * <p>新角色<b>没有任何权限</b>，这一点必须在答辩时讲清楚：角色只是权限的容器，
     * 建完还要去权限矩阵里勾选，用户的令牌才会带上对应的权限码。
     * 若一建好就自动继承某些权限，等于给了"绕过权限矩阵悄悄提权"的通道。
     *
     * <p>code 由领域层统一转大写并校验格式，因为它是 {@code @PreAuthorize} 的判断依据。
     */
    @Transactional(rollbackFor = Exception.class)
    public RoleVO create(Long operatorId, String code, String name) {
        Role role = Role.create(code, name);
        if (roleRepository.existsByCode(role.code())) {
            throw new BusinessException(ErrorCode.ROLE_CODE_EXISTS);
        }
        Role saved = roleRepository.save(role);
        log.info("新建角色：code={}, name={}, operatorId={}", saved.code(), saved.name(), operatorId);
        return RoleVO.of(saved, List.of());
    }

    /**
     * 修改角色名称。
     *
     * <p>允许改内置角色的中文名（"内容审核员" → "审核员"只是换个标签），
     * 但 code 永远不改 —— 改了之后所有 {@code hasRole('REVIEWER')} 都会失效，
     * 而这类失效不会报错，只会表现为"某人突然什么都没权限了"。
     */
    @Transactional(rollbackFor = Exception.class)
    public RoleVO rename(Long operatorId, Long roleId, String name) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));
        Role renamed = role.rename(name);
        roleRepository.save(renamed);
        log.info("角色改名：id={}, {} -> {}, operatorId={}", roleId, role.name(), renamed.name(), operatorId);
        return RoleVO.of(renamed, roleRepository.findPermissionIdsByRoleId(roleId));
    }

    /**
     * 删除自定义角色。
     *
     * <p>三条护栏，每条都对应一次真实会出事的操作：
     * <ol>
     *   <li><b>ADMIN 角色不可删</b> —— 它是权限的兜底来源，删了就没人能管理角色了；</li>
     *   <li><b>内置角色不可删</b> —— 代码里到处引用 {@code USER} / {@code REVIEWER} 这些编码，
     *       删掉角色后这些判断永远不会成立；</li>
     *   <li><b>有用户在用不可删</b> —— {@code sys_role} 没有逻辑删除列，这一行会真的消失，
     *       那些 {@code sys_user_role} 行会变成孤儿，用户登录时拿不到任何角色。</li>
     * </ol>
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long operatorId, Long roleId) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROLE_NOT_FOUND));
        if (role.isAdmin()) {
            throw new BusinessException(ErrorCode.ROLE_ADMIN_PROTECTED);
        }
        if (role.builtIn()) {
            throw new BusinessException(ErrorCode.BUILT_IN_ROLE_IMMUTABLE);
        }
        long users = roleRepository.countUsersByRoleId(roleId);
        if (users > 0) {
            throw new BusinessException(ErrorCode.ROLE_IN_USE,
                    "该角色下还有 " + users + " 个用户，请先调整这些用户的角色");
        }
        roleRepository.deleteById(roleId);
        log.info("删除角色：id={}, code={}, operatorId={}", roleId, role.code(), operatorId);
    }
}
