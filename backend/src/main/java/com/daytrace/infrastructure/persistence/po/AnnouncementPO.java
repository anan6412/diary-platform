package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公告表持久化对象，对应 {@code announcement}。
 *
 * <p>与 {@code DiaryPO} 一样启用逻辑删除：{@code @TableLogic} 让所有 select 自动带上
 * {@code deleted = 0}、{@code deleteById} 自动改写为 UPDATE，
 * 领域层因此不需要感知 {@code deleted} 列。
 *
 * <p>{@code status} 与 {@code pinned} 在库里都是 TINYINT（1/0），
 * 转成 {@code Integer} 而不是 {@code Boolean}，与 {@code DiaryPO.visibility} 同一处理；
 * 真正的语义在 {@code AnnouncementStatus} 与领域对象的 {@code pinned} 布尔值里。
 */
@Data
@TableName("announcement")
public class AnnouncementPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String content;

    private Long publisherId;

    /** 1 已发布，0 已下线。 */
    private Integer status;

    /** 1 置顶，0 普通。 */
    private Integer pinned;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
