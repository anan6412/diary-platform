package com.daytrace.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.daytrace.domain.model.Permission;
import com.daytrace.domain.repository.PermissionRepository;
import com.daytrace.infrastructure.persistence.mapper.SysPermissionMapper;
import com.daytrace.infrastructure.persistence.po.SysPermissionPO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 权限仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class PermissionRepositoryImpl implements PermissionRepository {

    private final SysPermissionMapper permissionMapper;

    @Override
    public List<Permission> findAll() {
        return permissionMapper.selectList(Wrappers.<SysPermissionPO>lambdaQuery()
                        .orderByAsc(SysPermissionPO::getId))
                .stream().map(PermissionRepositoryImpl::toDomain).toList();
    }

    @Override
    public List<Permission> findByModule(String module) {
        return permissionMapper.selectList(Wrappers.<SysPermissionPO>lambdaQuery()
                        .eq(SysPermissionPO::getModule, module)
                        .orderByAsc(SysPermissionPO::getId))
                .stream().map(PermissionRepositoryImpl::toDomain).toList();
    }

    @Override
    public List<Permission> findByRoleId(Long roleId) {
        return permissionMapper.selectByRoleId(roleId).stream()
                .map(PermissionRepositoryImpl::toDomain).toList();
    }

    private static Permission toDomain(SysPermissionPO po) {
        return new Permission(po.getId(), po.getCode(), po.getName(), po.getModule());
    }
}
