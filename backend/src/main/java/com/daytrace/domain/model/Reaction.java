package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 互动聚合根 —— 一条"某人对某篇日记的点赞或收藏"。
 *
 * <p>这个聚合刻意做得很薄，只守护三条规则：
 * <ol>
 *   <li><b>身份合法</b>：日记和人都在，由 create 的参数守；</li>
 *   <li><b>不能给自己互动</b>：给自己的日记点赞/收藏是刷数据的典型手法，
 *       在领域层直接拒绝，避免每个调用方各写一遍；</li>
 *   <li><b>不可变</b>：互动只有"存在/不存在"两种状态，没有内容可改，
 *       所以没有 edit 方法；取消就是删除记录。</li>
 * </ol>
 *
 * <p>"能不能对这篇日记互动"（公开性校验）放在应用层，因为需要读 Diary；
 * 聚合根不依赖日记，保持领域边界清晰 —— 与 {@code Comment} 同一套设计。
 */
@Getter
public class Reaction {

    private final Long id;
    private final Long diaryId;
    private final Long userId;
    private final ReactionType type;
    private final LocalDateTime createdAt;

    private Reaction(Long id, Long diaryId, Long userId, ReactionType type, LocalDateTime createdAt) {
        this.id = id;
        this.diaryId = diaryId;
        this.userId = userId;
        this.type = type;
        this.createdAt = createdAt;
    }

    /** 仓储还原，不做校验：库里已有的数据就是既成事实。 */
    public static Reaction restore(Long id, Long diaryId, Long userId, ReactionType type,
                                   LocalDateTime createdAt) {
        return new Reaction(id, diaryId, userId, type, createdAt);
    }

    /**
     * 发起一次互动。
     *
     * @param diaryOwnerId 日记作者，用于拦截"给自己互动"
     */
    public static Reaction create(Long diaryId, Long userId, ReactionType type, Long diaryOwnerId) {
        if (diaryId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "互动目标日记不能为空");
        }
        if (userId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "互动人不能为空");
        }
        if (type == null) {
            throw new BusinessException(ErrorCode.REACTION_TYPE_INVALID);
        }
        if (Objects.equals(userId, diaryOwnerId)) {
            throw new BusinessException(ErrorCode.REACTION_NOT_ALLOWED_ON_OWN,
                    "不能给自己的日记" + type.getLabel());
        }
        return new Reaction(null, diaryId, userId, type, null);
    }

    public boolean isOwnedBy(Long userId) {
        return userId != null && Objects.equals(this.userId, userId);
    }

    public boolean isType(ReactionType type) {
        return this.type == type;
    }
}
