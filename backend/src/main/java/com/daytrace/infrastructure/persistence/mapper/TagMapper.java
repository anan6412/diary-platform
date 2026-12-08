package com.daytrace.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.daytrace.infrastructure.persistence.po.TagPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 标签表 Mapper。
 *
 * <p>下面两个计数用原生 SQL 是<b>刻意</b>的：{@code uk_tag_name} 唯一索引不含 {@code deleted} 列，
 * 软删除的标签依旧占着名字。MyBatis-Plus 的 {@code Wrapper} 会自动补 {@code deleted = 0}，
 * 用它判断"是否重名"会漏掉已删除的同名标签，最终把 {@code DuplicateKeyException} 漏成 500。
 */
@Mapper
public interface TagMapper extends BaseMapper<TagPO> {

    @Select("SELECT COUNT(*) FROM tag WHERE name = #{name}")
    long countByNameIncludingDeleted(@Param("name") String name);

    @Select("SELECT COUNT(*) FROM tag WHERE name = #{name} AND id <> #{excludeId}")
    long countByNameIncludingDeletedExcept(@Param("name") String name, @Param("excludeId") Long excludeId);
}
