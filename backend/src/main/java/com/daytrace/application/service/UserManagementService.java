package com.daytrace.application.service;

import com.daytrace.application.dto.RoleVO;
import com.daytrace.application.port.SessionInvalidator;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.UserListItem;
import com.daytrace.application.query.UserListQuery;
import com.daytrace.application.query.UserQueryPort;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.model.User;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 用户管理用例（后台）。
 *
 * <p>这一层只做三件事：取聚合、调领域方法、落库。所有"能不能做"的判断都拆成两个层次：
 * <ul>
 *   <li><b>操作者有没有资格</b> —— 由 {@code @PreAuthorize} 在进入本类之前完成；</li>
 *   <li><b>这件事本身是否合法</b> —— 在本类里判断，因为它依赖多个聚合（目标用户 + 当前管理员数量）。</li>
 * </ul>
 * 分开的好处：权限规则变了只改注解，业务规则变了只改这里，互不牵连。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserQueryPort userQueryPort;
    private final SessionInvalidator sessionInvalidator;

    @Transactional(readOnly = true)
    public PageResult<UserListItem> list(UserListQuery query) {
        return userQueryPort.search(query);
    }

    @Transactional(readOnly = true)
    public UserListItem detail(Long userId) {
        return userQueryPort.findDetail(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public List<RoleVO> listRoles() {
        List<Role> roles = roleRepository.findAll();
        var permissionIds = roleRepository.findPermissionIdsByRoleIds(
                roles.stream().map(Role::id).toList());
        return roles.stream()
                .map(role -> RoleVO.of(role, permissionIds.getOrDefault(role.id(), List.of())))
                .toList();
    }

    /**
     * 启用 / 禁用账号。
     *
     * <p>三个容易漏掉的点：
     * <ol>
     *   <li><b>不能禁用自己</b>：不然管理员一气之下点了自己，谁都救不回来；</li>
     *   <li><b>不能禁用最后一个管理员</b>：同上，只是把事故从"个人误操作"扩大到"全系统失控"；</li>
     *   <li><b>禁用后必须让旧令牌立刻失效</b>：{@code disable()} 递增了令牌版本，
     *       这里再把版本缓存清掉，否则最多 5 分钟内对方还能正常调接口。</li>
     * </ol>
     */
    @Transactional(rollbackFor = Exception.class)
    public UserListItem changeStatus(Long operatorId, Long targetId, boolean enable) {
        User target = requireUser(targetId);

        if (!enable) {
            if (Objects.equals(operatorId, targetId)) {
                throw new BusinessException(ErrorCode.CANNOT_OPERATE_SELF, "不能禁用自己的账号");
            }
            ensureNotLastAdmin(target);
        }

        // 已经是目标状态就直接返回：重复点击"禁用"不该报错，也不该白白多递增一次令牌版本
        if (target.isDisabled() == !enable) {
            return detail(targetId);
        }

        User updated = enable ? target.enable() : target.disable();
        userRepository.save(updated);
        sessionInvalidator.invalidateAll(targetId);
        log.info("账号状态变更：targetId={}, enabled={}, operatorId={}", targetId, enable, operatorId);
        return detail(targetId);
    }

    /**
     * 手动解锁。
     *
     * <p>锁定本来会按时间自动过期，这个接口是为了让管理员在用户被误锁时不必干等，
     * 同时把失败计数清零——否则解锁后只要再错一次，又会立刻触发新的锁定。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserListItem unlock(Long operatorId, Long targetId) {
        User target = requireUser(targetId);
        userRepository.save(target.unlock());
        log.info("手动解锁：targetId={}, operatorId={}", targetId, operatorId);
        return detail(targetId);
    }

    /**
     * 覆盖式分配角色。
     *
     * <p>角色决定了权限集，而权限集在令牌签发时就被固化进令牌了。所以改完角色必须
     * 递增令牌版本——否则"刚被降成普通用户、却还能审核日记"这种事会一直持续到令牌过期。
     *
     * <p>禁止修改自己的角色：管理员把自己的 ADMIN 去掉之后，页面上的入口会立刻消失，
     * 且无法再改回来，只能直接改库。这类操作留一个"先让别人来做"的硬约束更安全。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserListItem assignRoles(Long operatorId, Long targetId, List<Long> roleIds) {
        if (Objects.equals(operatorId, targetId)) {
            throw new BusinessException(ErrorCode.CANNOT_OPERATE_SELF, "不能修改自己的角色");
        }

        User target = requireUser(targetId);
        List<Long> requested = roleIds == null ? List.of() : roleIds.stream()
                .filter(Objects::nonNull).distinct().toList();
        if (requested.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "至少需要保留一个角色");
        }

        List<Role> allRoles = roleRepository.findAll();
        var knownIds = allRoles.stream().map(Role::id).toList();
        for (Long roleId : requested) {
            if (!knownIds.contains(roleId)) {
                throw new BusinessException(ErrorCode.ROLE_NOT_FOUND, "角色不存在：" + roleId);
            }
        }

        Long adminRoleId = allRoles.stream()
                .filter(Role::isAdmin).map(Role::id).findFirst().orElse(null);
        boolean losesAdmin = userRepository.findRoleCodesByUserId(targetId).contains(Role.ADMIN)
                && (adminRoleId == null || !requested.contains(adminRoleId));
        if (losesAdmin) {
            ensureNotLastAdmin(target);
        }

        userRepository.assignRoles(targetId, requested);
        userRepository.save(target.bumpTokenVersion());
        sessionInvalidator.invalidateAll(targetId);
        log.info("角色分配：targetId={}, roles={}, operatorId={}", targetId, requested, operatorId);
        return detail(targetId);
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    /**
     * 目标用户如果是管理员，确认"弄掉他之后还有人能管系统"。
     */
    private void ensureNotLastAdmin(User target) {
        if (!userRepository.findRoleCodesByUserId(target.getId()).contains(Role.ADMIN)) {
            return;
        }
        if (userQueryPort.countUsableAdminsExcluding(target.getId()) == 0) {
            throw new BusinessException(ErrorCode.LAST_ADMIN_PROTECTED);
        }
    }
}
