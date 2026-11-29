package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 角色表持久化对象，对应 {@code sys_role}。该表没有逻辑删除列，角色下线走 {@code built_in} 约束拦截。
 */
@Data
@TableName("sys_role")
public class SysRolePO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String name;

    private String description;

    /** 1 内置（禁止删除），0 自定义。 */
    private Integer builtIn;

    private Integer sort;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
