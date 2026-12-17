package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 互动表持久化对象，对应 {@code reaction}。
 *
 * <p>不启用 {@code @TableLogic}：取消点赞/收藏是物理删除，
 * 这样"取消后再次点赞"直接插新行，不会撞唯一索引 {@code uk_reaction}。
 */
@Data
@TableName("reaction")
public class ReactionPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long diaryId;

    private Long userId;

    /** LIKE / FAVORITE，值取自 {@code ReactionType.name()}。 */
    private String type;

    private LocalDateTime createdAt;
}
