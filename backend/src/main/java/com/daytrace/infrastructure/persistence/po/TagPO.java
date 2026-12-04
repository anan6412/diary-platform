package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 标签表，对应 {@code tag}。
 *
 * <p>{@code uk_tag_name} 是不带 {@code deleted} 的唯一索引，
 * 因此删除标签后同名标签无法重建 —— 这是刻意的：标签是给全站共用的分类维度，
 * "删了再建一个同名不同 ID 的"会让历史日记上的标签突然指向另一批内容。
 * 真要改分类体系，用改名（UPDATE）而不是删了重建。
 */
@Data
@TableName("tag")
public class TagPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String color;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
