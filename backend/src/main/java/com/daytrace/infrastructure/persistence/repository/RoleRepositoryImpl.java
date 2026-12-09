package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.infrastructure.persistence.mapper.SysRoleMapper;
import com.daytrace.infrastructure.persistence.mapper.SysRolePermissionMapper;
import com.daytrace.infrastructure.persistence.mapper.SysUserRoleMapper;
import com.daytrace.infrastructure.persistence.po.SysRolePO;
import com.daytrace.infrastructure.persistence.po.SysRolePermissionPO;
import com.daytrace.infrastructure.persistence.po.SysUserRolePO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 角色仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class RoleRepositoryImpl implements RoleRepository {

    private final SysRoleMapper roleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Override
    public Optional<Role> findByCode(String code) {
        SysRolePO po = roleMapper.selectOne(
                Wrappers.<SysRolePO>lambdaQuery().eq(SysRolePO::getCode, code));
        return Optional.ofNullable(po).map(RoleRepositoryImpl::toDomain);
    }

    @Override
    public Optional<Role> findById(Long id) {
        return Optional.ofNullable(roleMapper.selectById(id)).map(RoleRepositoryImpl::toDomain);
    }

    @Override
    public List<Role> findAll() {
        return roleMapper.selectList(Wrappers.<SysRolePO>lambdaQuery()
                        .orderByAsc(SysRolePO::getSort).orderByAsc(SysRolePO::getId))
                .stream().map(RoleRepositoryImpl::toDomain).toList();
    }

    @Override
    public List<Long> findPermissionIdsByRoleId(Long roleId) {
        return rolePermissionMapper.selectList(Wrappers.<SysRolePermissionPO>lambdaQuery()
                        .eq(SysRolePermissionPO::getRoleId, roleId))
                .stream().map(SysRolePermissionPO::getPermissionId).toList();
    }

    @Override
    public Map<Long, List<Long>> findPermissionIdsByRoleIds(Collection<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return Map.of();
        }
        return rolePermissionMapper.selectList(Wrappers.<SysRolePermissionPO>lambdaQuery()
                        .in(SysRolePermissionPO::getRoleId, roleIds))
                .stream()
                .collect(Collectors.groupingBy(SysRolePermissionPO::getRoleId,
                        Collectors.mapping(SysRolePermissionPO::getPermissionId, Collectors.toList())));
    }

    @Override
    public void replacePermissions(Long roleId, List<Long> permissionIds) {
        rolePermissionMapper.delete(Wrappers.<SysRolePermissionPO>lambdaQuery()
                .eq(SysRolePermissionPO::getRoleId, roleId));
        if (permissionIds == null || permissionIds.isEmpty()) {
            return;
        }
        permissionIds.stream().distinct()
                .map(permissionId -> SysRolePermissionPO.of(roleId, permissionId))
                .forEach(rolePermissionMapper::insert);
    }

    @Override
    public boolean existsByCode(String code) {
        if (code == null || code.isBlank()) {
            return false;
        }
        return roleMapper.selectCount(Wrappers.<SysRolePO>lambdaQuery()
                .eq(SysRolePO::getCode, code.trim().toUpperCase())) > 0;
    }

    @Override
    public Role save(Role role) {
        SysRolePO po = new SysRolePO();
        po.setCode(role.code());
        po.setName(role.name());
        po.setBuiltIn(role.builtIn() ? 1 : 0);
        if (role.id() == null) {
            po.setSort(0);
            roleMapper.insert(po);
            return toDomain(po);
        }
        // 只更新展示名：code 与 built_in 一旦入库就不再受这个接口影响
        roleMapper.update(null, Wrappers.<SysRolePO>lambdaUpdate()
                .eq(SysRolePO::getId, role.id())
                .set(SysRolePO::getName, role.name()));
        return role;
    }

    @Override
    public void deleteById(Long id) {
        if (id == null) {
            return;
        }
        // 先清角色-权限关联：sys_role_permission 有外键级联，但显式删一次
        // 能让"删角色"这件事的影响面在代码里看得见，而不是藏在 DDL 里
        rolePermissionMapper.delete(Wrappers.<SysRolePermissionPO>lambdaQuery()
                .eq(SysRolePermissionPO::getRoleId, id));
        roleMapper.deleteById(id);
    }

    @Override
    public long countUsersByRoleId(Long roleId) {
        if (roleId == null) {
            return 0L;
        }
        Long total = userRoleMapper.selectCount(Wrappers.<SysUserRolePO>lambdaQuery()
                .eq(SysUserRolePO::getRoleId, roleId));
        return total == null ? 0L : total;
    }

    private static Role toDomain(SysRolePO po) {
        return new Role(po.getId(), po.getCode(), po.getName(),
                po.getBuiltIn() != null && po.getBuiltIn() == 1);
    }
}
