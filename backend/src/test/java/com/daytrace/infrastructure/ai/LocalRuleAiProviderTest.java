package com.daytrace.infrastructure.ai;

import com.daytrace.application.port.AiCompletion;
import com.daytrace.domain.model.AiScene;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地降级实现测试。
 *
 * <p>虽然只是"保底"，也要保证输出可用且确定：摘要不抛异常、标签命中关键词、
 * 情绪判定方向正确、provider 标识固定为 local-fallback（Service 靠它设 degraded）。
 */
class LocalRuleAiProviderTest {

    private final LocalRuleAiProvider provider = new LocalRuleAiProvider();

    @Test
    @DisplayName("摘要：取首句，标识为 local-fallback")
    void summaryUsesFirstSentence() {
        AiCompletion result = provider.complete(AiScene.SUMMARY, "",
                "今天去跑步了，很开心。晚上还吃了火锅。");

        assertTrue(result.content().startsWith("今天去跑步了"));
        assertEquals("local-fallback", result.provider());
    }

    @Test
    @DisplayName("标签推荐：按关键词命中并去重")
    void tagSuggestionHitsKeywords() {
        AiCompletion result = provider.complete(AiScene.TAG_SUGGEST, "",
                "今天复习了课程，晚上去跑步，还一起吃了美食。");

        assertTrue(result.content().contains("学习"));
        assertTrue(result.content().contains("运动"));
        assertTrue(result.content().contains("美食"));
    }

    @Test
    @DisplayName("情绪分析：正面词多于负面词判为积极")
    void moodDetectPositive() {
        AiCompletion result = provider.complete(AiScene.MOOD_REPORT, "",
                "今天很开心，考试顺利，特别满足，也很喜欢。");

        assertTrue(result.content().contains("积极"));
    }

    @Test
    @DisplayName("情绪分析：负面词占多判为消极")
    void moodDetectNegative() {
        AiCompletion result = provider.complete(AiScene.MOOD_REPORT, "",
                "今天很累，很焦虑，工作失败，感到沮丧和疲惫。");

        assertTrue(result.content().contains("消极"));
    }

    @Test
    @DisplayName("空正文不抛异常，返回空摘要（健壮性）")
    void emptyContentIsSafe() {
        AiCompletion result = provider.complete(AiScene.SUMMARY, "", "");

        assertEquals("", result.content());
    }
}
