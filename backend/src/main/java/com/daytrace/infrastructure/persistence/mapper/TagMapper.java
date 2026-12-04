package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.TagPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标签表 Mapper。
 */
@Mapper
public interface TagMapper extends BaseMapper<TagPO> {
}
