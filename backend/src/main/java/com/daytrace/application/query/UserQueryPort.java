package com.daytrace.application.query;

import java.util.Optional;

/**
 * 用户读模型查询端口。
 *
 * <p>为什么和 {@code UserRepository} 并存：
 * <ul>
 *   <li>仓储面向「聚合」——进出都是 {@code User} 实体，用于业务写入；</li>
 *   <li>端口面向「列表」——进出都是读模型，可以一次 JOIN 出角色、可以分页，
 *       不必为了展示去重建聚合，也不让分页这种查询概念污染领域层。</li>
 * </ul>
 * 这就是常说的「读写分离在代码结构上的最小体现」：不是非得拆库拆服务。
 */
public interface UserQueryPort {

    /** 分页查询用户，支持关键词、状态、角色三种过滤。 */
    PageResult<UserListItem> search(UserListQuery query);

    Optional<UserListItem> findDetail(Long userId);

    /**
     * 除指定用户外，还有几个「可登录的管理员」。
     *
     * <p>返回 0 意味着：再把这个用户禁用或降权，系统就没有管理员了。
     * 这类"把自己锁在门外"的事故在真实运维里非常常见，必须在服务端拦住。
     */
    long countUsableAdminsExcluding(Long userId);
}
