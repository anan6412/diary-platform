package com.daytrace.application.port;

/**
 * 资源归属校验端口。
 *
 * <p>为什么单独抽一个端口：判断"这条日记是不是当前用户的"需要回表查询，
 * 属于基础设施能力；而 {@code @PreAuthorize} 的判定逻辑属于安全层。
 * 把查询藏在端口后面，权限判定器就只依赖一个接口，单元测试可以直接用假实现，
 * 不必起数据库。
 *
 * <p>语义边界：只判断「存在且属于该用户」，不做任何状态判断
 * （例如"已下架的日记还能不能改"由日记聚合自己决定）。
 */
public interface ResourceOwnershipChecker {

    /**
     * @param resourceType 资源类型，如 {@code diary}
     * @param resourceId   资源主键
     * @param userId       待校验的用户主键
     * @return 资源存在且归属该用户时为 {@code true}；资源不存在同样返回 {@code false}
     */
    boolean isOwnedBy(String resourceType, Long resourceId, Long userId);
}
