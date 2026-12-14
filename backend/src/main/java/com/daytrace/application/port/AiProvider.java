package com.daytrace.application.port;

import com.daytrace.domain.model.AiScene;

/**
 * 大模型调用端口（依赖倒置）。
 *
 * <p>application 层只依赖这个接口，不依赖具体的 HTTP 客户端或某家厂商的 SDK。
 * 好处有二：单元测试可以注入假实现，不必真的联网；将来换模型只改 infrastructure
 * 里的适配器，业务编排一行不动。
 *
 * <p><b>入参刻意不是完整日记对象</b>：调用方必须自己决定送什么文本进模型，
 * 并且已经做完归属校验。这个端口不负责、也无法判断数据该不该被送出去。
 */
public interface AiProvider {

    /**
     * 让模型按给定指令处理文本。
     *
     * @param scene       使用场景，仅用于调用方标识与审计，实现方可据此微调参数
     * @param instruction 系统指令（告诉模型扮演什么角色、按什么格式输出）
     * @param text        待处理的正文
     * @return 归一化后的调用结果
     * @throws AiProviderException 调用失败（超时、限流、鉴权失败等），由上层如实转成 503
     */
    AiCompletion complete(AiScene scene, String instruction, String text);

    /** 当前提供方标识，用于审计与响应展示。 */
    String providerName();
}
