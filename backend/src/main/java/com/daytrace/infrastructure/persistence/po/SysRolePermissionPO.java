package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 角色-权限关联表，对应 {@code sys_role_permission}。
 */
@Data
@TableName("sys_role_permission")
public class SysRolePermissionPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long roleId;

    private Long permissionId;

    private LocalDateTime createdAt;

    public static SysRolePermissionPO of(Long roleId, Long permissionId) {
        SysRolePermissionPO po = new SysRolePermissionPO();
        po.setRoleId(roleId);
        po.setPermissionId(permissionId);
        return po;
    }
}
