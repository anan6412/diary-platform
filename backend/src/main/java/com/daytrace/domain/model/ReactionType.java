package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import lombok.Getter;

import java.util.Arrays;

/**
 * 互动类型：点赞 / 收藏。
 *
 * <p>刻意做成枚举而不是数据库中可配的字典：这两种行为在业务语义上完全不同 ——
 * 点赞是轻量表态、会显示在日记的互动数里；收藏是私人书签、只对自己可见。
 * 允许运营随意加类型会让"互动数怎么算、谁能看"变成无解的问题。
 */
@Getter
public enum ReactionType {

    LIKE("点赞"),
    FAVORITE("收藏");

    private final String label;

    ReactionType(String label) {
        this.label = label;
    }

    /** 从接口传入的字符串解析；大小写不敏感，非法值直接 400。 */
    public static ReactionType of(String value) {
        if (value == null) {
            throw new BusinessException(ErrorCode.REACTION_TYPE_INVALID, "互动类型不能为空");
        }
        return Arrays.stream(values())
                .filter(type -> type.name().equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.REACTION_TYPE_INVALID,
                        "互动类型只能是 LIKE 或 FAVORITE"));
    }
}
