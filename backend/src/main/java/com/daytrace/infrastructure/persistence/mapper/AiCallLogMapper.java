package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.AiCallLogPO;
import org.apache.ibatis.annotations.Mapper;

/** AI 调用审计表 Mapper：只插入，不查询更新，用 MyBatis-Plus 通用方法即可。 */
@Mapper
public interface AiCallLogMapper extends BaseMapper<AiCallLogPO> {
}
