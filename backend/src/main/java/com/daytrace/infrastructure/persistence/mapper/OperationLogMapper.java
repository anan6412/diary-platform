package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.OperationLogPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 操作审计日志 Mapper。
 *
 * <p>只用到 {@code BaseMapper} 的 {@code insert / selectPage / selectObjs}，
 * 没有自定义 SQL：筛选条件全部在查询适配器里用条件构造器表达，
 * 改条件时不必在 Java 与 XML 之间来回对照。
 */
@Mapper
public interface OperationLogMapper extends BaseMapper<OperationLogPO> {
}
