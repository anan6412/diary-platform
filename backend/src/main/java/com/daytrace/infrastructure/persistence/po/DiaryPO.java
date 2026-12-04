package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 日记表持久化对象，对应 {@code diary}。
 *
 * <p>注意 {@code visibility} 在库里是 {@code TINYINT}（0 私密 / 1 公开），
 * 而领域模型里是 {@code boolean}。这种"存储用数字、代码用布尔"的差异由仓储层消化，
 * 不让 {@code 1/0} 这种魔法值渗出到业务代码里。
 */
@Data
@TableName("diary")
public class DiaryPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long authorId;

    private String title;

    private String content;

    /** AI 摘要，D8 接入后由异步任务回填。 */
    private String summary;

    /** AI 情绪标签：HAPPY/SAD/ANXIOUS/CALM/ANGRY。 */
    private String mood;

    /** 0 私密，1 公开。 */
    private Integer visibility;

    /** DRAFT/PENDING/PUBLISHED/REJECTED/TAKEN_DOWN/PRIVATE。 */
    private String status;

    private LocalDate diaryDate;

    private Integer wordCount;

    private LocalDateTime publishedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
