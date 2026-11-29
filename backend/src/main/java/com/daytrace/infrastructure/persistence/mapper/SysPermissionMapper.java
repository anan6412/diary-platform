package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.SysPermissionPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 权限表 Mapper。
 *
 * <p>权限聚合走两跳 JOIN（user_role → role_permission），一次查询取全，不做"N+1 查角色再逐个查权限"。
 * 数据量是 22 条权限 × 4 个角色，JOIN 的成本可以忽略，换来的是判定口径唯一。
 */
@Mapper
public interface SysPermissionMapper extends BaseMapper<SysPermissionPO> {

    /** 用户的有效权限码，供签发 Token 与 {@code /me/permissions} 使用。 */
    @Select("""
            SELECT DISTINCT p.code
            FROM sys_permission p
            JOIN sys_role_permission rp ON rp.permission_id = p.id
            JOIN sys_user_role ur ON ur.role_id = rp.role_id
            WHERE ur.user_id = #{userId}
            ORDER BY p.code
            """)
    List<String> selectCodesByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT p.*
            FROM sys_permission p
            JOIN sys_role_permission rp ON rp.permission_id = p.id
            WHERE rp.role_id = #{roleId}
            ORDER BY p.id
            """)
    List<SysPermissionPO> selectByRoleId(@Param("roleId") Long roleId);
}
