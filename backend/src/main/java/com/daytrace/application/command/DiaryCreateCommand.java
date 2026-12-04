package com.daytrace.application.command;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * 新建日记命令。
 *
 * <p><b>刻意不包含 authorId</b>：作者身份只从登录态取。
 * 如果命令对象里留着这个字段，总会有人在 Controller 里写成
 * {@code new DiaryCreateCommand(request.authorId(), ...)}，
 * 那一刻就凭空多出一个"替别人发日记"的入口。
 *
 * @param publicVisible 作者是否希望公开；即便为 {@code true}，新建后也只是草稿，需走审核
 */
public record DiaryCreateCommand(
        String title,
        String content,
        LocalDate diaryDate,
        Boolean publicVisible,
        List<Long> tagIds
) {

    /** 一篇文章挂 5 个以上标签，筛选就失去意义了，这里直接截断而不是报错。 */
    private static final int MAX_TAGS = 5;

    public boolean publicWanted() {
        return Boolean.TRUE.equals(publicVisible);
    }

    public List<Long> normalizedTagIds() {
        return normalize(tagIds);
    }

    static List<Long> normalize(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        return tagIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .limit(MAX_TAGS)
                .toList();
    }
}
