package com.daytrace.domain.model;

/**
 * AI 能力的使用场景。
 *
 * <p>与 {@code ai_call_log.scene} 列一一对应，落库时直接取 {@code name()}。
 * 每个场景对应业务上的一种意图，而不是一种模型调用方式 —— 换模型、换 prompt 都不影响这里。
 *
 * <p>场景本身就是权限边界的一部分：无论哪个场景，调用前都必须先确认
 * "当前用户有权看到这篇日记"，绝不能把别人日记的正文送进模型。
 */
public enum AiScene {

    /** 单篇日记摘要。 */
    SUMMARY("日记摘要"),

    /** 根据日记正文推荐标签。 */
    TAG_SUGGEST("标签推荐"),

    /** 一段时间内日记的情绪分布报告。 */
    MOOD_REPORT("情绪报告");

    private final String displayName;

    AiScene(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
