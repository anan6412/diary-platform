package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.DiaryPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 日记表 Mapper。
 *
 * <p>没有任何自定义 SQL：写侧全部走 {@code BaseMapper} 的通用方法，
 * 读侧那套带范围过滤的复杂查询集中在 {@code DiaryQueryAdapter} 里用条件构造器表达，
 * 避免 SQL 散落在 XML 与注解两处、改一处漏一处。
 */
@Mapper
public interface DiaryMapper extends BaseMapper<DiaryPO> {
}
