package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 权限表持久化对象，对应 {@code sys_permission}。
 */
@Data
@TableName("sys_permission")
public class SysPermissionPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 权限码，如 {@code diary:audit}。 */
    private String code;

    private String name;

    private String module;

    private String description;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
