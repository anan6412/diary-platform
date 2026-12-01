package com.daytrace.domain.repository;

import com.daytrace.domain.model.Role;

import java.util.Collection;
import java.util.List;
import java.util.Map;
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

    /**
     * 批量取多个角色的权限 ID（一次查询）。
     *
     * <p>权限矩阵页面会同时展示全部角色，若逐角色查询就是 4 次往返；
     * 虽然只有 4 个角色，但"列表页按条查询"是一种会被复制的坏习惯。
     *
     * @return roleId → permissionId 列表，没有权限的角色不出现在 map 里
     */
    Map<Long, List<Long>> findPermissionIdsByRoleIds(Collection<Long> roleIds);

    /** 覆盖式重设角色权限：先清空再写入。 */
    void replacePermissions(Long roleId, List<Long> permissionIds);
}
