package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.DiaryTagPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 日记-标签关联表 Mapper（物理删除，无逻辑删除列）。
 */
@Mapper
public interface DiaryTagMapper extends BaseMapper<DiaryTagPO> {
}
