package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审核流水表，对应 {@code diary_audit_record}。
 *
 * <p>只增不改：没有 {@code updated_at}，也没有 {@code deleted}。
 * 一条流水被"修改"过，它就不再是证据了。
 */
@Data
@TableName("diary_audit_record")
public class DiaryAuditRecordPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long diaryId;

    private String fromStatus;

    private String toStatus;

    /** submit/withdraw/approve/reject/unpublish/takedown。 */
    private String action;

    private Long operatorId;

    private String operatorRole;

    private String remark;

    private LocalDateTime createdAt;
}
