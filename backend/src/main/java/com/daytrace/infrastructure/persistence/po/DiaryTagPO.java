package com.daytrace.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 日记-标签关联表，对应 {@code diary_tag}。
 *
 * <p>这张表没有 {@code deleted} 字段：关联被删除就是真的删掉，
 * 保留"曾经挂过这个标签"的历史没有业务价值，反而会让唯一索引 {@code uk_diary_tag} 失效。
 */
@Data
@TableName("diary_tag")
public class DiaryTagPO {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long diaryId;

    private Long tagId;

    private LocalDateTime createdAt;

    public static DiaryTagPO of(Long diaryId, Long tagId) {
        DiaryTagPO po = new DiaryTagPO();
        po.setDiaryId(diaryId);
        po.setTagId(tagId);
        return po;
    }
}
