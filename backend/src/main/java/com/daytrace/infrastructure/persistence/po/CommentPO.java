package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论表持久化对象，对应 {@code comment}。
 *
 * <p>与公告同一套软删除策略：{@code @TableLogic} 让 MyBatis-Plus 自动给每条查询追加
 * {@code deleted = 0}，逻辑删除时自动转成 UPDATE，领域层不需要知道这一列的存在。
 */
@Data
@TableName("comment")
public class CommentPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long diaryId;

    private Long authorId;

    private String content;

    /** VISIBLE / HIDDEN。 */
    private String status;

    private Long hiddenBy;

    private LocalDateTime hiddenAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
