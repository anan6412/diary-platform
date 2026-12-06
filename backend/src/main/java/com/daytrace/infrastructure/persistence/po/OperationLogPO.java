package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作审计日志持久化对象，对应 {@code sys_operation_log}。
 *
 * <p>不加 {@code @TableLogic}：这张表没有 {@code deleted} 列，也不允许被业务代码删除。
 * 审计记录一旦可删就失去意义 —— 能删日志的人就能擦掉自己的痕迹。
 */
@Data
@TableName("sys_operation_log")
public class OperationLogPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人，未认证为 null（登录失败、注册）。 */
    private Long userId;

    /** 操作人登录名快照，用户改名后仍能还原当时是谁。 */
    private String username;

    private String module;

    private String action;

    private String method;

    /** 请求路径，不含查询串。 */
    private String uri;

    private String ip;

    /** 1 成功，0 失败。 */
    private Integer success;

    private Integer costMs;

    /** 参数摘要，写入前已脱敏并截断到 1000 字符。 */
    private String detail;

    private LocalDateTime createdAt;
}
