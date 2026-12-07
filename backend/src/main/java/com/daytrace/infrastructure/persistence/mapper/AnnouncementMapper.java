package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.AnnouncementPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 公告表 Mapper。
 *
 * <p>不写自定义 SQL：置顶优先的排序、状态过滤都放在 {@code AnnouncementQueryAdapter}
 * 用 Lambda/QueryWrapper 表达， SQL 由 MyBatis-Plus 生成，与 {@code ReportMapper} 一致。
 */
@Mapper
public interface AnnouncementMapper extends BaseMapper<AnnouncementPO> {
}
