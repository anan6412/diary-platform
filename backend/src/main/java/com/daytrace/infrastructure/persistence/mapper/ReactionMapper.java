package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.ReactionPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 互动表 Mapper。
 *
 * <p>不写自定义 SQL：统计、exists、列表拼装都在 {@code ReactionQueryAdapter}
 * 用 QueryWrapper 表达，与 {@code AnnouncementMapper} 一致。
 */
@Mapper
public interface ReactionMapper extends BaseMapper<ReactionPO> {
}
