package com.daytrace.infrastructure.persistence.po;

import lombok.Data;

import java.time.LocalDate;

/**
 * 按日聚合的一行计数（仅供统计查询使用，不是数据表映射）。
 *
 * <p>列别名必须与字段同名（{@code day} / {@code total}），
 * 否则 MyBatis 不会自动映射，拿到的两个字段全是 null。
 */
@Data
public class DailyCountRow {

    private LocalDate day;

    private Long total;
}
