package com.daytrace.domain.repository;

import com.daytrace.domain.model.Role;
import com.daytrace.domain.model.User;

import java.time.LocalDateTime;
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

    /**
     * 逻辑删除账号。
     *
     * <p>不做物理删除：日记、审核流水、举报、通知都引用 {@code user_id}，
     * 物理删会让这些历史记录变成孤儿，"这篇日记是谁写的"永远答不上来。
     *
     * <p>代价是用户名与邮箱仍占着唯一索引 —— 所以 {@link #existsByUsername}
     * 与 {@link #existsByEmail} 必须查"含已删除"的全集，否则"删掉 alice 再建 alice"
     * 会穿过应用层校验、最后撞索引变成 500。
     */
    void deleteById(Long id);

    /**
     * 记录最近登录时间。
     *
     * <p>没有做成 {@code save} 的一部分：登录时间的更新只在登录成功时发生一次，
     * 与"业务字段变更"是两回事，混在 save 里会让每次保存都多写一列。
     */
    void updateLastLoginAt(Long userId, LocalDateTime at);

    /** 覆盖式分配角色：先清空再写入，保证结果与入参一致。 */
    void assignRoles(Long userId, List<Long> roleIds);

    List<Role> findRolesByUserId(Long userId);

    List<String> findRoleCodesByUserId(Long userId);

    /** 拥有某角色的全部用户 ID，用于角色权限变更后批量失效令牌。 */
    List<Long> findUserIdsByRoleId(Long roleId);

    /**
     * 把某角色下所有用户的令牌版本 +1。
     *
     * <p>为什么必须做：角色的权限集变了，但令牌里存的是签发那一刻的权限快照。
     * 不递增版本号，被收回权限的用户直到令牌自然过期都还能继续调用接口
     * ——"后台已经取消了权限、前台照样能用"是这类系统最典型的安全漏洞。
     *
     * @return 受影响的用户 ID，调用方据此清理缓存
     */
    List<Long> bumpTokenVersionByRoleId(Long roleId);

    /**
     * 取用户的有效权限码（经 user_role → role_permission 两跳聚合）。
     *
     * <p>这个方法是登录签发 Token 与 {@code /me/permissions} 的数据源，必须与
     * {@code @PreAuthorize} 的判断口径完全一致。
     */
    List<String> findPermissionCodesByUserId(Long userId);
}
