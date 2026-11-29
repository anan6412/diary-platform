package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户表持久化对象，对应 {@code sys_user}。
 *
 * <p>PO 只做「表结构的 Java 镜像」：不加任何业务方法，不参与校验。
 * 所有规则判断都在领域模型 {@link com.daytrace.domain.model.User} 里，两者由仓储实现负责转换。
 */
@Data
@TableName("sys_user")
public class SysUserPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String email;

    /** BCrypt 哈希，禁止明文。 */
    private String passwordHash;

    private String nickname;

    private String avatarUrl;

    /** 1 正常，0 禁用。 */
    private Integer status;

    private Integer failedLoginCount;

    private LocalDateTime lockedUntil;

    /** 令牌版本号：改密、禁用、角色变更时自增，使旧 Token 失效。 */
    private Integer tokenVersion;

    private LocalDateTime lastLoginAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
