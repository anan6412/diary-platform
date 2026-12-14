package com.daytrace.application.port;

/**
 * 一次大模型调用的归一化返回。
 *
 * <p>把"模型返回了什么"和"这次调用花了多少"放在同一个值对象里，
 * application 层拿到后既可以直接取文本给前端，也可以原样交给审计端口落
 * {@code ai_call_log} —— 不必让上层知道底层用的是 OpenAI 兼容协议还是别的东西。
 *
 * @param content       模型输出的文本
 * @param provider      提供方标识，如 {@code deepseek}
 * @param model         模型名，如 {@code deepseek-chat}
 * @param promptTokens  输入 token 数（无法统计时为 0）
 * @param outputTokens  输出 token 数（无法统计时为 0）
 * @param costMs        调用耗时（毫秒）
 */
public record AiCompletion(
        String content,
        String provider,
        String model,
        int promptTokens,
        int outputTokens,
        long costMs
) {
}
