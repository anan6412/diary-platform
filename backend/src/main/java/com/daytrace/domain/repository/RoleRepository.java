package com.daytrace.domain.repository;

import com.daytrace.domain.model.Role;

import java.util.List;
import java.util.Optional;

/**
 * 角色仓储。
 */
public interface RoleRepository {

    Optional<Role> findByCode(String code);

    Optional<Role> findById(Long id);

    List<Role> findAll();

    /** 角色当前关联的权限 ID 集合，用于权限矩阵的勾选状态回显。 */
    List<Long> findPermissionIdsByRoleId(Long roleId);

    /** 覆盖式重设角色权限：先清空再写入。 */
    void replacePermissions(Long roleId, List<Long> permissionIds);
}
