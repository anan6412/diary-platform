package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知持久化对象，对应 {@code notification}。
 *
 * <p>这张表没有 {@code deleted} 列：通知不软删也不硬删，
 * 但它是所有表里唯一一张<b>按接收者隔离</b>的数据，
 * 所以所有查询都必须带 {@code user_id}，这一约束在仓储接口签名里强制。
 *
 * <p>{@code read_flag} 用 {@code Integer} 而非 {@code Boolean}，
 * 与 {@code AnnouncementPO.pinned} 同一处理：库里是 TINYINT，
 * 布尔语义只在领域对象上暴露。
 */
@Data
@TableName("notification")
public class NotificationPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 接收者。 */
    private Long userId;

    /** 枚举名，如 {@code DIARY_APPROVED}。 */
    private String type;

    private String title;

    private String content;

    /** 前端跳转路径。 */
    private String link;

    /** 关联业务类型：DIARY / REPORT / ANNOUNCEMENT。 */
    private String bizType;

    private Long bizId;

    /** 0 未读，1 已读。 */
    private Integer readFlag;

    private LocalDateTime createdAt;
}
