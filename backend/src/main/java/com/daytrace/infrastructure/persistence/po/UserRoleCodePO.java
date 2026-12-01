package com.daytrace.infrastructure.persistence.po;

import lombok.Data;

/**
 * 「用户 ID → 角色编码」的投影结果，不对应任何一张表。
 *
 * <p>用途只有一个：用户列表一次查出整页用户的角色，避免每条记录再查一次（N+1）。
 * 单独建这个 PO 而不是复用 {@link SysRolePO}，是因为查询只取两列，
 * 拿整行对象会让"这到底是实体还是投影"变得含糊。
 */
@Data
public class UserRoleCodePO {

    private Long userId;

    private String code;
}
