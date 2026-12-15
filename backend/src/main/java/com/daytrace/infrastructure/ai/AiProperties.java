package com.daytrace.infrastructure.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 配置，绑定 {@code application.yml} 里已预留的 {@code daytrace.ai.*}。
 *
 * <p>properties 里所有值都有默认值（见 yml），所以本地直接跑、不配环境变量也能启动；
 * 只有真正调用模型时才会检查 {@code api-key} 是否为空，未配置则明确报错。
 */
@Component
@ConfigurationProperties(prefix = "daytrace.ai")
public class AiProperties {

    /** 提供方标识，仅用于响应展示与审计。 */
    private String provider = "qwen";

    /** 通义千问 OpenAI 兼容模式的 API 根地址（阿里云百炼 DashScope）。 */
    private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";

    /** API Key，生产必须通过 DASHSCOPE_API_KEY 环境变量注入，不落在仓库里。 */
    private String apiKey = "";

    /** 模型名，默认 qwen3.7-plus。 */
    private String model = "qwen3.7-plus";

    /** 调用超时（秒）。 */
    private int timeoutSeconds = 30;

    /** 每日调用配额，预留给后续限流。 */
    private int dailyQuota = 20;

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public int getDailyQuota() {
        return dailyQuota;
    }

    public void setDailyQuota(int dailyQuota) {
        this.dailyQuota = dailyQuota;
    }

    /** Key 是否可用（去空白后非空）。 */
    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
