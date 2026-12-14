package com.daytrace.infrastructure.ai;

import com.daytrace.application.port.AiCompletion;
import com.daytrace.application.port.AiProviderException;
import com.daytrace.domain.model.AiScene;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 HTTP 适配器测试：用 JDK 自带的 HttpServer 起一个本地桩，
 * 验证它确实按 OpenAI 兼容协议发请求并解析响应，而不是靠本地规则糊弄。
 */
class OpenAiCompatibleAiProviderTest {

    private HttpServer server;
    private int port;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    @Test
    @DisplayName("按 OpenAI 兼容协议 POST 到 /chat/completions，并解析 token 用量")
    void callsRealHttpEndpointAndParsesResponse() throws Exception {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        startStubServer(capturedBody, capturedAuth);

        AiCompletion result = provider("test-key").complete(
                AiScene.SUMMARY, "请摘要", "今天去跑步了。");

        assertEquals("测试摘要", result.content());
        assertEquals("qwen", result.provider());
        assertEquals("qwen3.7-plus", result.model());
        assertEquals(11, result.promptTokens());
        assertEquals(7, result.outputTokens());
        assertEquals("Bearer test-key", capturedAuth.get());
        String body = capturedBody.get();
        assertTrue(body.contains("\"model\":\"qwen3.7-plus\""));
        assertTrue(body.contains("\"role\":\"system\""));
        assertTrue(body.contains("请摘要"));
        assertTrue(body.contains("今天去跑步了。"));
    }

    @Test
    @DisplayName("未配置 API Key：直接失败，不发起任何 HTTP 调用")
    void missingKeyFailsFast() {
        AiProviderException ex = assertThrows(AiProviderException.class,
                () -> provider("").complete(AiScene.SUMMARY, "指令", "正文"));

        assertTrue(ex.getMessage().contains("DASHSCOPE_API_KEY"));
    }

    private OpenAiCompatibleAiProvider provider(String apiKey) {
        AiProperties properties = new AiProperties();
        properties.setProvider("qwen");
        properties.setBaseUrl("http://127.0.0.1:" + port + "/v1");
        properties.setApiKey(apiKey);
        properties.setModel("qwen3.7-plus");
        properties.setTimeoutSeconds(5);
        return new OpenAiCompatibleAiProvider(properties, new ObjectMapper());
    }

    private void startStubServer(AtomicReference<String> body, AtomicReference<String> auth)
            throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/v1/chat/completions", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] response = ("{\"choices\":[{\"message\":{\"content\":\"测试摘要\"}}],"
                    + "\"usage\":{\"prompt_tokens\":11,\"completion_tokens\":7}}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
    }
}
