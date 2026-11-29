package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.SysRolePermissionPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色-权限关联表 Mapper。
 */
@Mapper
public interface SysRolePermissionMapper extends BaseMapper<SysRolePermissionPO> {
}
