package com.daytrace.application.port;

/**
 * 大模型调用失败。
 *
 * <p>这是一个"可预期的技术异常"：网络超时、上游限流、Key 失效都会抛它，
 * 由应用层捕获后走降级，而不是让它冒泡成 500。所以它是 unchecked，且不带堆栈填充。
 */
public class AiProviderException extends RuntimeException {

    public AiProviderException(String message) {
        super(message, null, false, false);
    }

    public AiProviderException(String message, Throwable cause) {
        super(message, cause, false, false);
    }
}
