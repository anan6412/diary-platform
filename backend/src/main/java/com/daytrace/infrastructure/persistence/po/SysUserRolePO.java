package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户-角色关联表，对应 {@code sys_user_role}。
 *
 * <p>关联表没有独立主键语义，{@code id} 只为满足 InnoDB 自增习惯；
 * 唯一约束是 {@code (user_id, role_id)}，重复分配由数据库兜底。
 */
@Data
@TableName("sys_user_role")
public class SysUserRolePO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long roleId;

    private LocalDateTime createdAt;

    public static SysUserRolePO of(Long userId, Long roleId) {
        SysUserRolePO po = new SysUserRolePO();
        po.setUserId(userId);
        po.setRoleId(roleId);
        return po;
    }
}
