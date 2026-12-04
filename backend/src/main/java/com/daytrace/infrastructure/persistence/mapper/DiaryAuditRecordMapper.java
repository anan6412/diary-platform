package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.DiaryAuditRecordPO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审核流水表 Mapper。
 */
@Mapper
public interface DiaryAuditRecordMapper extends BaseMapper<DiaryAuditRecordPO> {
}
