package com.daytrace.infrastructure.persistence.mapper;

import com.daytrace.infrastructure.persistence.po.DailyCountRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 运营统计 Mapper。
 *
 * <p>全是 COUNT，走索引不需要额外优化：{@code diary} 有 {@code idx_diary_status}、
 * {@code sys_user} 有主键、{@code report} 有 {@code idx_report_status}，
 * 单表计数在几万行量级是毫秒级。
 *
 * <p><b>注意 {@code report} 表没有 {@code deleted} 列</b>（举报记录不软删），
 * 所以这里不能像其它表那样拼 {@code deleted = 0}，否则直接语法错误。
 *
 * <p>状态值来自领域枚举的 {@code name()}，不在 SQL 里硬编码字符串：
 * 枚举改名时编译器会报错，硬编码只会静默地统计出 0。
 */
@Mapper
public interface StatsMapper {

    @Select("SELECT COUNT(*) FROM diary WHERE deleted = 0")
    long countDiaries();

    @Select("SELECT COUNT(*) FROM diary WHERE deleted = 0 AND status = #{status}")
    long countDiariesByStatus(@Param("status") String status);

    @Select("SELECT COUNT(*) FROM sys_user WHERE deleted = 0")
    long countUsers();

    @Select("SELECT COUNT(*) FROM sys_user WHERE deleted = 0 AND status = #{status}")
    long countUsersByStatus(@Param("status") int status);

    @Select("SELECT COUNT(*) FROM report")
    long countReports();

    @Select("SELECT COUNT(*) FROM report WHERE status = #{status}")
    long countReportsByStatus(@Param("status") String status);

    @Select("SELECT COUNT(*) FROM announcement WHERE deleted = 0 AND status = #{status}")
    long countAnnouncementsByStatus(@Param("status") String status);

    /**
     * 近 N 天每日新建的日记数。
     *
     * <p>{@code DATE(created_at)} 用的是数据库会话时区，与 {@code created_at} 的写入口径一致，
     * 不会出现"写入按东八区、分组按 UTC"导致跨零点错位的问题。
     */
    @Select("SELECT DATE(created_at) AS day, COUNT(*) AS total FROM diary "
            + "WHERE deleted = 0 AND created_at >= #{from} "
            + "GROUP BY DATE(created_at)")
    List<DailyCountRow> countDiaryByDay(@Param("from") LocalDate from);
}
