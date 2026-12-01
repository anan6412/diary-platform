package com.daytrace.application.dto;

import com.daytrace.domain.model.Permission;

/**
 * 权限点视图。
 *
 * <p>不直接把领域 record {@code Permission} 返回给前端：领域对象一旦被序列化到公网，
 * 它的字段变更就变成了 API 破坏性变更，中间隔一层 VO 才留得住重构空间。
 */
public record PermissionVO(Long id, String code, String name, String module) {

    public static PermissionVO of(Permission permission) {
        return new PermissionVO(permission.id(), permission.code(), permission.name(), permission.module());
    }
}
