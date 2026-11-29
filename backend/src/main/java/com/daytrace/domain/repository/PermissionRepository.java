package com.daytrace.domain.repository;

import com.daytrace.domain.model.Permission;

import java.util.List;

/**
 * 权限仓储。权限数据由种子脚本维护，业务代码只读，不提供写入方法。
 */
public interface PermissionRepository {

    List<Permission> findAll();

    List<Permission> findByModule(String module);

    List<Permission> findByRoleId(Long roleId);
}
