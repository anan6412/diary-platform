package com.daytrace.infrastructure.ai;

import com.daytrace.application.port.AiCompletion;
import com.daytrace.application.port.AiProvider;
import com.daytrace.domain.model.AiScene;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 本地确定性降级实现（不联网、不需要 Key）。
 *
 * <p>它是"保底"而非"假数据"：摘要取正文首句，标签按关键词命中，情绪按情感词判定。
 * 结果可复现、能演示完整链路，且与 {@code degraded=true} 标识配套 —— 前端会明确标注
 * "本地规则结果"，不冒充大模型。答辩现场不配 Key 也能跑通，同时诚实。
 *
 * <p>由 {@link FallbackAiProvider} 在真实模型不可用时调用，本身不会被直接注入到业务层。
 */
@Component
public class LocalRuleAiProvider implements AiProvider {

    /** 降级实现的固定提供方标识，Service 据此设置 degraded 标志。 */
    public static final String FALLBACK_PROVIDER = "local-fallback";

    /** 标签关键词表：命中即推荐对应标签。 */
    private static final List<Map.Entry<String, List<String>>> TAG_RULES = List.of(
            entry("学习", List.of("学习", "考试", "复习", "课程", "作业", "back", "论文")),
            entry("工作", List.of("工作", "上班", "加班", "项目", "会议", "同事", "老板")),
            entry("运动", List.of("跑步", "健身", "运动", "打球", "游泳", "瑜伽")),
            entry("美食", List.of("吃", "美食", "做饭", "餐厅", "奶茶", "外卖")),
            entry("旅行", List.of("旅行", "旅游", "出差", "景点", "高铁", "飞机")),
            entry("心情", List.of("开心", "难过", "焦虑", "平静", "生气", "emo")),
            entry("生活", List.of("日常", "生活", "周末", "睡觉", "起床"))
    );

    /** 情感词表。 */
    private static final List<String> POSITIVE = List.of(
            "开心", "高兴", "快乐", "幸福", "顺利", "棒", "喜欢", "满足", "兴奋", "成功");
    private static final List<String> NEGATIVE = List.of(
            "难过", "沮丧", "焦虑", "生气", "累", "疲惫", "emo", "失败", "委屈", "烦");

    @Override
    public AiCompletion complete(AiScene scene, String instruction, String text) {
        long start = System.currentTimeMillis();
        String content = switch (scene) {
            case SUMMARY -> summarize(text);
            case TAG_SUGGEST -> String.join(",", suggestTags(text));
            case MOOD_REPORT -> analyzeMood(text);
        };
        return new AiCompletion(content, FALLBACK_PROVIDER, "local-rule-v1",
                0, 0, System.currentTimeMillis() - start);
    }

    @Override
    public String providerName() {
        return FALLBACK_PROVIDER;
    }

    /** 取前两句并截到 80 字，模拟"摘要"。 */
    private String summarize(String text) {
        String compact = text.replaceAll("\\s+", " ").trim();
        String first = compact.split("[。！？!?\\n]", 2)[0];
        String result = first.isEmpty() ? compact : first + "。";
        return result.length() > 80 ? result.substring(0, 80) + "…" : result;
    }

    /** 关键词命中式标签推荐，最多 5 个。 */
    private List<String> suggestTags(String text) {
        Set<String> tags = new LinkedHashSet<>();
        for (var rule : TAG_RULES) {
            for (String keyword : rule.getValue()) {
                if (text.contains(keyword)) {
                    tags.add(rule.getKey());
                    break;
                }
            }
            if (tags.size() >= 5) {
                break;
            }
        }
        return new ArrayList<>(tags);
    }

    /** 情感词计数式情绪判定。 */
    private String analyzeMood(String text) {
        int pos = countHits(text, POSITIVE);
        int neg = countHits(text, NEGATIVE);
        String mood;
        if (pos > neg) {
            mood = "积极";
        } else if (neg > pos) {
            mood = "消极";
        } else {
            mood = "平和";
        }
        return "情绪：" + mood + "（本地关键词判定，正面词 " + pos
                + " 个 / 负面词 " + neg + " 个）。";
    }

    private int countHits(String text, List<String> words) {
        return (int) words.stream().filter(text::contains).count();
    }

    private static <K, V> Map.Entry<K, V> entry(K key, V value) {
        return Map.entry(key, value);
    }
}
