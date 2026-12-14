package com.daytrace.application.dto;

import com.daytrace.application.port.AiCompletion;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * AI 能力对外结果。
 *
 * <p>把模型文本和"这次调用是真实模型还是本地降级"一起返回：后者让前端可以在界面上
 * 明确标注，避免把确定性规则的结果误当成大模型生成 —— 演示时如实说明比含糊带过更稳。
 *
 * @param content       结果文本（摘要 / 推荐标签 / 情绪结论）
 * @param provider      提供方，如 {@code deepseek} 或 {@code local-fallback}
 * @param model         模型名
 * @param degraded      是否走了本地降级
 * @param tags          标签推荐场景下的结构化标签（其他场景为空）
 */
@Schema(description = "AI 能力返回结果")
public record AiResultVO(
        @Schema(description = "结果文本") String content,
        @Schema(description = "提供方") String provider,
        @Schema(description = "模型名") String model,
        @Schema(description = "是否为本地降级结果") boolean degraded,
        @Schema(description = "推荐标签（标签推荐场景）") List<String> tags
) {

    public static AiResultVO of(AiCompletion completion, boolean degraded) {
        return new AiResultVO(completion.content(), completion.provider(),
                completion.model(), degraded, List.of());
    }

    public static AiResultVO of(AiCompletion completion, boolean degraded, List<String> tags) {
        return new AiResultVO(completion.content(), completion.provider(),
                completion.model(), degraded, tags);
    }
}
