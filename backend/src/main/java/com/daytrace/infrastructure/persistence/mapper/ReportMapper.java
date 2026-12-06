package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.ReportPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 举报表 Mapper。
 *
 * <p>同样不写自定义 SQL：读侧拼装放在 {@code ReportQueryAdapter}，
 * 唯一索引冲突由数据库抛 {@code DuplicateKeyException}，由应用层的事务回滚兜住。
 */
@Mapper
public interface ReportMapper extends BaseMapper<ReportPO> {
}
