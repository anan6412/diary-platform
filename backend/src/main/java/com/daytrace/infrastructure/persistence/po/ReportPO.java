package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 举报表持久化对象，对应 {@code report}。
 *
 * <p>这张表<b>没有</b> {@code deleted} 列，也刻意不加逻辑删除：
 * 举报记录是平台处置行为的证据链，处理完之后应当留档；
 * 真正需要"消失"的只有被举报的内容，由 {@code diary.deleted} 负责。
 */
@Data
@TableName("report")
public class ReportPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long diaryId;

    private Long reporterId;

    private String reason;

    /** PENDING / ACCEPTED / REJECTED。 */
    private String status;

    private Long handledBy;

    private String handleRemark;

    private LocalDateTime handledAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
