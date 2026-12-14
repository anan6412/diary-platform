package com.daytrace.infrastructure.ai;

import com.daytrace.application.port.AiCompletion;
import com.daytrace.application.port.AiProvider;
import com.daytrace.domain.model.AiScene;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 带降级的组合 Provider —— 业务层实际注入的就是它（{@code @Primary}）。
 *
 * <p>策略：
 * <ol>
 *   <li>配了 Key → 调真实模型（DeepSeekAiProvider）；</li>
 *   <li>没配 Key，或真实调用抛异常/超时 → 自动切到 {@link LocalRuleAiProvider}；</li>
 *   <li>把降级的完成情况原样返回，provider 标识为 {@code local-fallback}，
 *       上层据此把 {@code degraded=true} 如实透给前端。</li>
 * </ol>
 *
 * <p>为什么把降级放在端口层而不是 Service：Service 只应关心业务编排
 * （校验归属 → 取内容 → 调用 → 审计），"用哪个后端完成调用"是基础设施细节，
 * 不该渗进应用层。这样 Service 的单元测试只需注入一个假 AiProvider 即可。
 */
@Slf4j
@Component
@Primary
@RequiredArgsConstructor
public class FallbackAiProvider implements AiProvider {

    private final DeepSeekAiProvider deepSeekAiProvider;
    private final LocalRuleAiProvider localRuleAiProvider;
    private final AiProperties properties;

    @Override
    public AiCompletion complete(AiScene scene, String instruction, String text) {
        // 没配 Key，直接走本地规则，连无谓的 HTTP 请求都不发
        if (properties.hasApiKey()) {
            try {
                return deepSeekAiProvider.complete(scene, instruction, text);
            } catch (RuntimeException e) {
                log.warn("AI 真实调用失败，自动降级到本地规则。scene={}, reason={}",
                        scene, e.getMessage());
            }
        }
        AiCompletion fallback = localRuleAiProvider.complete(scene, instruction, text);
        log.info("AI 使用本地降级结果。scene={}, provider={}", scene, fallback.provider());
        return fallback;
    }

    @Override
    public String providerName() {
        return properties.hasApiKey() ? deepSeekAiProvider.providerName()
                : localRuleAiProvider.providerName();
    }
}
