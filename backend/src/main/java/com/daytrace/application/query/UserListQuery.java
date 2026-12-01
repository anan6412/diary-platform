package com.daytrace.application.query;

/**
 * 用户列表查询条件。
 *
 * <p>构造时就把页码与页大小夹到合法区间，而不是在校验注解里做：
 * 服务端也可能被定时任务、脚本直接调用，规范化放在对象自身最省心。
 * 上限 100 与 {@code PaginationInnerInterceptor#maxLimit} 保持一致，
 * 避免"参数校验放过 500、分页插件又默默截成 100"的口径不一致。
 *
 * @param page     页码，从 1 开始
 * @param size     每页条数，1-100
 * @param keyword  模糊匹配用户名 / 昵称 / 邮箱，可空
 * @param status   账号状态：1 正常，0 禁用；{@code null} 表示不限
 * @param roleCode 角色编码过滤，可空
 */
public record UserListQuery(
        int page,
        int size,
        String keyword,
        Integer status,
        String roleCode
) {

    private static final int MAX_PAGE_SIZE = 100;

    public UserListQuery {
        page = Math.max(page, 1);
        size = size <= 0 ? 10 : Math.min(size, MAX_PAGE_SIZE);
        keyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        roleCode = (roleCode == null || roleCode.isBlank()) ? null : roleCode.trim().toUpperCase();
    }

    public static UserListQuery of(int page, int size, String keyword, Integer status, String roleCode) {
        return new UserListQuery(page, size, keyword, status, roleCode);
    }
}
