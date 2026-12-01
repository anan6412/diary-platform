package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.infrastructure.persistence.mapper.SysRoleMapper;
import com.daytrace.infrastructure.persistence.mapper.SysRolePermissionMapper;
import com.daytrace.infrastructure.persistence.po.SysRolePO;
import com.daytrace.infrastructure.persistence.po.SysRolePermissionPO;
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

    private static Role toDomain(SysRolePO po) {
        return new Role(po.getId(), po.getCode(), po.getName(),
                po.getBuiltIn() != null && po.getBuiltIn() == 1);
    }
}
