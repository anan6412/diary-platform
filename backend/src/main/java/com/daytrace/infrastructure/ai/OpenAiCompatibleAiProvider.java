package com.daytrace.infrastructure.ai;

import com.daytrace.application.port.AiCompletion;
import com.daytrace.application.port.AiProvider;
import com.daytrace.application.port.AiProviderException;
import com.daytrace.domain.model.AiScene;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 真实大模型适配器：走 OpenAI 兼容的 {@code /chat/completions} 协议。
 *
 * <p>本项目当前接入<b>通义千问</b>（阿里云百炼 DashScope），
 * base-url 为 {@code https://dashscope.aliyuncs.com/compatible-mode/v1}，模型默认 {@code qwen3.7-plus}。
 * 由于走的是 OpenAI 兼容协议，将来换 DeepSeek、智谱等模型只改 {@code daytrace.ai.*} 配置，
 * 代码不用动 —— 这是"面向接口编程"的实际收益。
 *
 * <p>用 Spring Boot 3.2 自带的 {@link RestClient}，不引任何新依赖。
 *
 * <p><b>安全约束</b>：API Key 只从 {@code DASHSCOPE_API_KEY} 环境变量读，绝不写进日志；
 * 请求体只把已经过归属校验的日记正文发往模型，不发整条领域对象。
 */
@Slf4j
@Component
@Primary
@RequiredArgsConstructor
public class OpenAiCompatibleAiProvider implements AiProvider {

    private final AiProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public AiCompletion complete(AiScene scene, String instruction, String text) {
        // 本模块只会通过真实 HTTP 调用厂商 API，不做任何本地冒充。
        // 没配 Key 时明确失败，让调用方拿到干净的 503，而不是伪装成"AI 结果"。
        if (!properties.hasApiKey()) {
            throw new AiProviderException("未配置 AI API Key，请在环境变量中设置 DASHSCOPE_API_KEY");
        }

        long start = System.currentTimeMillis();
        try {
            // 摘要/标签/情绪都是简单抽取任务，不需要深度思考。
            // qwen3.7-plus 属于混合思考模型，默认开启思考会先生成大量 reasoning token，
            // 实测耗时 8~10 秒；关闭后官方数据可降 60%~75%，且不损失这类任务的答案质量。
            Map<String, Object> body = new HashMap<>();
            body.put("model", properties.getModel());
            body.put("messages", List.of(
                    Map.of("role", "system", "content", instruction),
                    Map.of("role", "user", "content", text)
            ));
            body.put("enable_thinking", false);
            body.put("temperature", 0.3);
            body.put("max_tokens", 512);
            String requestJson = objectMapper.writeValueAsString(body);

            String responseJson = client().post()
                    .uri(properties.getBaseUrl().replaceAll("/$", "") + "/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .body(requestJson)
                    .retrieve()
                    .body(String.class);

            if (responseJson == null) {
                throw new AiProviderException("模型返回空响应");
            }
            JsonNode root = objectMapper.readTree(responseJson);
            String content = root.path("choices").path(0).path("message").path("content").asText(null);
            if (content == null || content.isBlank()) {
                throw new AiProviderException("模型返回内容为空");
            }
            int promptTokens = root.path("usage").path("prompt_tokens").asInt(0);
            int outputTokens = root.path("usage").path("completion_tokens").asInt(0);
            long costMs = System.currentTimeMillis() - start;

            return new AiCompletion(content, providerName(), properties.getModel(),
                    promptTokens, outputTokens, costMs);
        } catch (AiProviderException e) {
            throw e;
        } catch (Exception e) {
            log.warn("AI 调用失败，场景={}，原因={}", scene, e.getMessage());
            throw new AiProviderException("模型调用失败：" + e.getMessage(), e);
        }
    }

    @Override
    public String providerName() {
        return properties.getProvider();
    }

    /** 每次新建 RestClient：配置（超时）来自 properties，且它是轻量对象。 */
    private RestClient client() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(properties.getTimeoutSeconds()));
        factory.setReadTimeout(Duration.ofSeconds(properties.getTimeoutSeconds()));
        return RestClient.builder().requestFactory(factory).build();
    }
}
