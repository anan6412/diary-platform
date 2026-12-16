package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.CommentPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 评论表 Mapper。
 *
 * <p>不写自定义 SQL：读侧拼装放在 {@code CommentQueryAdapter}，
 * 那里用 QueryWrapper 拼条件并批量补昵称。
 */
@Mapper
public interface CommentMapper extends BaseMapper<CommentPO> {
}
