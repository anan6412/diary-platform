package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.UserListItem;
import com.daytrace.application.query.UserListQuery;
import com.daytrace.application.query.UserQueryPort;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.model.UserStatus;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.infrastructure.persistence.mapper.SysRoleMapper;
import com.daytrace.infrastructure.persistence.mapper.SysUserMapper;
import com.daytrace.infrastructure.persistence.po.SysUserPO;
import com.daytrace.infrastructure.persistence.po.UserRoleCodePO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 用户读模型查询端口的 MyBatis-Plus 实现。
 *
 * <p>三处值得注意的实现细节：
 * <ol>
 *   <li><b>角色一次查全</b>：一页 20 个用户如果逐条查角色，就是 21 次往返。
 *       这里先用当前页的 ID 集合做一次 {@code IN} 查询，再在内存里分组。</li>
 *   <li><b>角色过滤用子查询而不是 JOIN</b>：JOIN 会让"一个用户多角色"变成多行，
 *       分页的 {@code total} 随之虚高；子查询保持"一行一用户"的语义。</li>
 *   <li><b>锁定状态按时间实时计算</b>：{@code locked_until} 只是个时间戳，
 *       库里并不存在"锁定"这个持久状态，过期即视为未锁定，不需要定时任务去改数据。</li>
 * </ol>
 */
@Repository
@RequiredArgsConstructor
public class UserQueryAdapter implements UserQueryPort {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final RoleRepository roleRepository;

    @Override
    public PageResult<UserListItem> search(UserListQuery query) {
        LambdaQueryWrapper<SysUserPO> wrapper = Wrappers.lambdaQuery();

        if (query.keyword() != null) {
            String keyword = query.keyword();
            wrapper.and(w -> w.like(SysUserPO::getUsername, keyword)
                    .or().like(SysUserPO::getNickname, keyword)
                    .or().like(SysUserPO::getEmail, keyword));
        }
        if (query.status() != null) {
            wrapper.eq(SysUserPO::getStatus, query.status());
        }
        if (query.roleCode() != null) {
            Long roleId = roleRepository.findByCode(query.roleCode()).map(Role::id).orElse(null);
            if (roleId == null) {
                // 不存在的角色不该被当成"全部"，否则前端传错参数会拿到一整页数据
                return PageResult.empty(query.page(), query.size());
            }
            wrapper.inSql(SysUserPO::getId,
                    "SELECT user_id FROM sys_user_role WHERE role_id = " + roleId);
        }
        wrapper.orderByDesc(SysUserPO::getId);

        Page<SysUserPO> page = userMapper.selectPage(new Page<>(query.page(), query.size()), wrapper);
        return PageResult.of(toItems(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public Optional<UserListItem> findDetail(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }
        SysUserPO po = userMapper.selectById(userId);
        if (po == null) {
            return Optional.empty();
        }
        return Optional.of(toItem(po, roleMapper.selectRoleCodesByUserId(userId)));
    }

    @Override
    public long countUsableAdminsExcluding(Long userId) {
        return userMapper.countUsableAdmins(Role.ADMIN, userId == null ? -1L : userId);
    }

    private List<UserListItem> toItems(List<SysUserPO> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = records.stream().map(SysUserPO::getId).toList();
        Map<Long, List<String>> rolesByUser = roleMapper.selectRoleCodesByUserIds(userIds).stream()
                .collect(Collectors.groupingBy(UserRoleCodePO::getUserId,
                        Collectors.mapping(UserRoleCodePO::getCode, Collectors.toList())));
        return records.stream()
                .map(po -> toItem(po, rolesByUser.getOrDefault(po.getId(), List.of())))
                .toList();
    }

    private static UserListItem toItem(SysUserPO po, List<String> roles) {
        LocalDateTime now = LocalDateTime.now();
        boolean locked = po.getLockedUntil() != null && po.getLockedUntil().isAfter(now);
        return new UserListItem(
                po.getId(),
                po.getUsername(),
                po.getEmail(),
                po.getNickname(),
                UserStatus.of(po.getStatus() == null ? UserStatus.ACTIVE.getCode() : po.getStatus()).name(),
                locked,
                po.getFailedLoginCount() == null ? 0 : po.getFailedLoginCount(),
                roles,
                po.getLastLoginAt(),
                po.getCreatedAt());
    }
}
