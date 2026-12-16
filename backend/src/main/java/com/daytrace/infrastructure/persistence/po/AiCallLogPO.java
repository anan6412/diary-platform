package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * AI 调用审计表，对应 {@code ai_call_log}。
 *
 * <p>纯追加日志：只有 {@code created_at}，没有 {@code updated_at} 和 {@code deleted}。
 * 一行记录一次调用，成功失败都留痕，便于成本追溯与问题排查。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("ai_call_log")
public class AiCallLogPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long diaryId;

    /** 场景：SUMMARY / TAG_SUGGEST / MOOD_REPORT。 */
    private String scene;

    private String provider;

    private String model;

    private Integer promptTokens;

    private Integer outputTokens;

    private Integer costMs;

    /** 1 成功，0 失败。 */
    private Integer success;

    private String errorMessage;

    private LocalDateTime createdAt;
}
