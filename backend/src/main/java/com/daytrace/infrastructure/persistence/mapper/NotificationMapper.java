package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.NotificationPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站内通知 Mapper。
 *
 * <p>没有自定义 SQL：分页、未读数、标已读全部能用 {@code LambdaQueryWrapper} 表达，
 * 加原生 SQL 只会多一处需要同步维护的列名。
 */
@Mapper
public interface NotificationMapper extends BaseMapper<NotificationPO> {
}
