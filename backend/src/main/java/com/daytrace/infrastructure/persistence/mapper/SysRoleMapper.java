package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.SysRolePO;
import com.daytrace.infrastructure.persistence.po.UserRoleCodePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色表 Mapper。
 */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRolePO> {

    /** 用户拥有的角色编码，登录时写入 Token 的 {@code roles} 声明。 */
    @Select("""
            SELECT DISTINCT r.code
            FROM sys_role r
            JOIN sys_user_role ur ON ur.role_id = r.id
            WHERE ur.user_id = #{userId}
            ORDER BY r.code
            """)
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);

    /**
     * 一页用户的角色编码（一次查询取全）。
     *
     * <p>用户列表若不这么做，就是"查 20 个用户 + 20 次查角色"的 N+1，
     * 在列表页这种高频入口上，响应时间会随页大小线性增长。
     */
    @Select("""
            <script>
            SELECT ur.user_id AS userId, r.code AS code
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id IN
            <foreach collection="userIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            ORDER BY ur.user_id, r.id
            </script>
            """)
    List<UserRoleCodePO> selectRoleCodesByUserIds(@Param("userIds") List<Long> userIds);
}
