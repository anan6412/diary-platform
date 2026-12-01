package com.daytrace.infrastructure.persistence.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 资源归属查询 Mapper。
 *
 * <p>刻意只返回 {@code COUNT} 而不是整行：权限判定只关心"是不是他的"，
 * 不需要把日记正文读进内存——那既浪费带宽，也让一个鉴权判断有可能把敏感内容带进日志。
 */
@Mapper
public interface ResourceOwnershipMapper {

    @Select("""
            SELECT COUNT(1) FROM diary
            WHERE id = #{resourceId} AND author_id = #{userId} AND deleted = 0
            """)
    long countDiaryOwnedBy(@Param("resourceId") Long resourceId, @Param("userId") Long userId);
}
