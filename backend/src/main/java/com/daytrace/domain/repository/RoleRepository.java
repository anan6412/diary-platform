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

    /** 角色编码是否已被占用。 */
    boolean existsByCode(String code);

    /**
     * 保存角色：id 为空时插入，否则只更新展示名。
     *
     * <p>更新分支刻意不写 {@code code} 与 {@code built_in}：code 是权限判断的依据，
     * 内置标记是"能不能删"的依据，两者都不该被一次改名顺手改掉。
     *
     * @return 带主键的角色
     */
    Role save(Role role);

    /**
     * 物理删除角色行。
     *
     * <p>{@code sys_role} 没有 {@code deleted} 列，这一行是真的会消失。
     * 因此调用方必须先在应用层确认"非内置 + 无用户占用"，否则删掉之后
     * 那些 {@code sys_user_role} 行会变成指向空角色的孤儿，用户登录时拿不到任何权限。
     */
    void deleteById(Long id);

    /** 该角色下的用户数，删除前的占用检查。 */
    long countUsersByRoleId(Long roleId);
}
