package com.daytrace.application.command;

import java.time.LocalDate;
import java.util.List;

/**
 * 编辑日记命令（全量覆盖）。
 *
 * <p>用 PUT 语义而不是 PATCH：日记编辑器的提交本来就是整篇内容，
 * 覆盖式提交天然幂等，也避免"某个字段没传到底是表示清空还是不改"的歧义。
 *
 * <p>与 {@link DiaryCreateCommand} 一样不带 operatorId —— 谁在操作由调用方
 * （应用服务）从登录态拿到后传入，命令本身只描述"要改成什么"。
 *
 * @param tagIds 覆盖式重设，传空列表表示清空标签
 */
public record DiaryUpdateCommand(
        Long diaryId,
        String title,
        String content,
        LocalDate diaryDate,
        Boolean publicVisible,
        List<Long> tagIds
) {

    public boolean publicWanted() {
        return Boolean.TRUE.equals(publicVisible);
    }

    public List<Long> normalizedTagIds() {
        return DiaryCreateCommand.normalize(tagIds);
    }
}
