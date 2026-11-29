package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.SysUserRolePO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户-角色关联表 Mapper。增删都走条件构造器，无需自定义 SQL。
 */
@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRolePO> {
}
