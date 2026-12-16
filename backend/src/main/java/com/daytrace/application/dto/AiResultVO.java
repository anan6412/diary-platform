package com.daytrace.application.dto;

import com.daytrace.application.port.AiCompletion;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * AI 能力对外结果。
 *
 * <p>内容全部来自真实大模型 HTTP 调用，不含任何本地降级标识 ——
 * 调用失败会直接以 {@code AI_UNAVAILABLE(503)} 返回错误，不会伪装成成功结果。
 *
 * @param content       结果文本（摘要 / 推荐标签 / 情绪结论）
 * @param provider      提供方，如 {@code qwen}
 * @param model         模型名
 * @param promptTokens  输入 token 数
 * @param outputTokens  输出 token 数
 * @param costMs        调用耗时（毫秒）
 * @param tags          标签推荐场景下的结构化标签（其他场景为空）
 */
@Schema(description = "AI 能力返回结果")
public record AiResultVO(
        @Schema(description = "结果文本") String content,
        @Schema(description = "提供方") String provider,
        @Schema(description = "模型名") String model,
        @Schema(description = "输入 token 数") int promptTokens,
        @Schema(description = "输出 token 数") int outputTokens,
        @Schema(description = "调用耗时毫秒") long costMs,
        @Schema(description = "推荐标签（标签推荐场景）") List<String> tags
) {

    public static AiResultVO of(AiCompletion completion) {
        return new AiResultVO(completion.content(), completion.provider(), completion.model(),
                completion.promptTokens(), completion.outputTokens(), completion.costMs(), List.of());
    }

    public static AiResultVO of(AiCompletion completion, List<String> tags) {
        return new AiResultVO(completion.content(), completion.provider(), completion.model(),
                completion.promptTokens(), completion.outputTokens(), completion.costMs(), tags);
    }
}
