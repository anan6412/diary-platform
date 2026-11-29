package com.daytrace.domain.repository;

import com.daytrace.domain.model.Role;
import com.daytrace.domain.model.User;

import java.util.List;
import java.util.Optional;

/**
 * 用户仓储。
 *
 * <p>接口放在领域层，实现放在基础设施层——这是 DDD 依赖倒置的关键：领域不 import MyBatis，
 * 换持久化实现（MyBatis / JPA / 内存版）不需要改动领域与应用层的任何一行代码。
 */
public interface UserRepository {

    Optional<User> findById(Long id);

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    /** 用户名是否已存在。逻辑删除的账号仍占用唯一索引，因此这里必须查全部记录。 */
    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    /**
     * 保存用户：id 为空时插入，否则更新。
     *
     * @return 带主键的持久化后对象
     */
    User save(User user);

    /** 覆盖式分配角色：先清空再写入，保证结果与入参一致。 */
    void assignRoles(Long userId, List<Long> roleIds);

    List<Role> findRolesByUserId(Long userId);

    List<String> findRoleCodesByUserId(Long userId);

    /**
     * 取用户的有效权限码（经 user_role → role_permission 两跳聚合）。
     *
     * <p>管理员返回全部权限；其余角色按关联表聚合。这个方法是登录签发 Token
     * 与 {@code /me/permissions} 的数据源，必须与 {@code @PreAuthorize} 的判断口径完全一致。
     */
    List<String> findPermissionCodesByUserId(Long userId);
}
