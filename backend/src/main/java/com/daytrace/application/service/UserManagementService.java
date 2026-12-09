package com.daytrace.application.service;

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
import com.daytrace.domain.service.PasswordHasher;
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
    private final PasswordHasher passwordHasher;

    @Transactional(readOnly = true)
    public PageResult<UserListItem> list(UserListQuery query) {
        return userQueryPort.search(query);
    }

    @Transactional(readOnly = true)
    public UserListItem detail(Long userId) {
        return userQueryPort.findDetail(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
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

    /**
     * 管理员新建用户。
     *
     * <p>先查重再插入，但这只是"友好提示"，不是并发保障：两个请求同时通过查重后，
     * 唯一索引才是最终裁决者，{@code UserRepositoryImpl.insert} 会把
     * {@code DuplicateKeyException} 翻译成业务异常，前端拿到的是 409 而不是 500。
     *
     * <p>未指定角色时默认分配 USER —— "创建一个没有任何角色的账号"没有意义，
     * 他登录后什么都做不了，还会让角色分配的演示看上去像漏了数据。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserListItem create(Long operatorId, String username, String email, String rawPassword,
                               String nickname, List<Long> roleIds) {
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }
        if (email != null && !email.isBlank() && userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        User created = userRepository.save(
                User.register(username, email, passwordHasher.encode(rawPassword), nickname));
        List<Long> resolved = resolveRoleIds(roleIds);
        userRepository.assignRoles(created.getId(), resolved);

        log.info("新建用户：id={}, username={}, roles={}, operatorId={}",
                created.getId(), created.getUsername(), resolved, operatorId);
        return detail(created.getId());
    }

    /**
     * 修改用户资料（昵称、邮箱）。后台管理员与用户自助走同一段逻辑，
     * 区别只在进入时的权限判断：管理员改别人用 {@code user:manage}，改自己用登录态即可。
     *
     * <p>邮箱查重要排除"本来就是这个邮箱"的情况，否则"只改昵称、不动邮箱"会被自己拦住。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserListItem update(Long operatorId, Long targetId, String nickname, String email) {
        User target = requireUser(targetId);
        boolean emailChanged = email != null && !email.isBlank()
                && !email.equalsIgnoreCase(target.getEmail() == null ? "" : target.getEmail());
        if (emailChanged && userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        userRepository.save(target.updateProfile(nickname, email));
        log.info("修改用户资料：targetId={}, operatorId={}", targetId, operatorId);
        return detail(targetId);
    }

    /**
     * 删除账号（逻辑删除）。
     *
     * <p>三道护栏：不能删自己（会把当前会话的主人删掉）、不能删最后一个管理员、
     * 删除时同步清掉角色关联，不留指向已删用户的孤儿行。
     *
     * <p>一个必须知道的后果：账号是逻辑删除，用户名与邮箱<b>仍然占着唯一索引</b>，
     * 所以删掉的用户名不能再被注册。这是刻意的 —— 否则"alice 发了违规内容、注销、
     * 再用同一个名字重新出现"就成了一个洗白通道。真要让名字复用，只能物理删除或改名。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long operatorId, Long targetId) {
        if (Objects.equals(operatorId, targetId)) {
            throw new BusinessException(ErrorCode.CANNOT_OPERATE_SELF, "不能删除自己的账号");
        }
        User target = requireUser(targetId);
        ensureNotLastAdmin(target);

        userRepository.assignRoles(targetId, List.of());
        userRepository.deleteById(targetId);
        sessionInvalidator.invalidateAll(targetId);
        log.info("删除用户：targetId={}, username={}, operatorId={}",
                targetId, target.getUsername(), operatorId);
    }

    /**
     * 解析要分配的角色 ID：没传就默认 USER，传了就必须都存在。
     *
     * <p>不允许"一个角色都不给"：没有角色的账号登录后拿到的权限集是空的，
     * 每个接口都 403，看起来像系统坏了，排查成本远高于在这里直接拒绝。
     */
    private List<Long> resolveRoleIds(List<Long> roleIds) {
        List<Role> allRoles = roleRepository.findAll();
        if (roleIds == null || roleIds.isEmpty()) {
            return allRoles.stream()
                    .filter(role -> Role.USER.equals(role.code()))
                    .map(Role::id)
                    .toList();
        }
        List<Long> requested = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        List<Long> knownIds = allRoles.stream().map(Role::id).toList();
        for (Long roleId : requested) {
            if (!knownIds.contains(roleId)) {
                throw new BusinessException(ErrorCode.ROLE_NOT_FOUND, "角色不存在：" + roleId);
            }
        }
        return requested;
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
