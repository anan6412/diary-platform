package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.AiResultVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.AiApplicationService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.annotation.RateLimit;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 能力接口（作用于用户自己的日记）。
 *
 * <p><b>权限设计：</b>能力级用 {@code ai:summary}，播种数据里 4 个角色都有 ——
 * 这是"每个登录用户都能对自己的日记用 AI"，不是特权。真正的边界是<b>数据归属</b>：
 * Service 里强制校验只有作者本人能处理这篇日记，改路径里的 diaryId 指向别人日记会被
 * {@code DIARY_NOT_OWNED} 拒绝。能力放行 + 数据收紧，两者缺一不可。
 *
 * <p>三个接口都标注 {@code @AuditLog}：AI 调用会消耗成本，谁在什么时间用了必须可追溯；
 * 同时 {@code ai_call_log} 表会记更细的 token / 耗时 / 成败。
 *
 * <p>{@code @RateLimit} 防止单用户刷接口烧掉配额。
 */
@Tag(name = "AI 能力", description = "日记摘要、标签推荐、情绪分析（仅处理本人日记）")
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AiController {

    private final AiApplicationService aiApplicationService;

    @Operation(summary = "日记摘要",
            description = "生成指定日记的简短摘要；无 API Key 时自动用本地规则并标记 degraded。")
    @PostMapping("/summary/{diaryId}")
    @PreAuthorize("hasPermission(null, 'ai:summary')")
    @AuditLog(module = "AI", action = "日记摘要")
    @RateLimit(key = "ai:summary", limit = 60, windowSeconds = 3600,
            message = "AI 摘要调用太频繁，请稍后再试")
    public R<AiResultVO> summary(@AuthenticationPrincipal LoginUser operator,
                                 @PathVariable @NotNull Long diaryId) {
        return R.ok(aiApplicationService.summary(operator, diaryId));
    }

    @Operation(summary = "标签推荐",
            description = "根据日记正文推荐 3~5 个中文标签。")
    @PostMapping("/tags/{diaryId}")
    @PreAuthorize("hasPermission(null, 'ai:summary')")
    @AuditLog(module = "AI", action = "标签推荐")
    @RateLimit(key = "ai:tags", limit = 60, windowSeconds = 3600,
            message = "AI 标签推荐调用太频繁，请稍后再试")
    public R<AiResultVO> suggestTags(@AuthenticationPrincipal LoginUser operator,
                                     @PathVariable @NotNull Long diaryId) {
        return R.ok(aiApplicationService.suggestTags(operator, diaryId));
    }

    @Operation(summary = "情绪分析",
            description = "判断指定日记的主要情绪并给出依据。")
    @PostMapping("/mood/{diaryId}")
    @PreAuthorize("hasPermission(null, 'ai:summary')")
    @AuditLog(module = "AI", action = "情绪分析")
    @RateLimit(key = "ai:mood", limit = 60, windowSeconds = 3600,
            message = "AI 情绪分析调用太频繁，请稍后再试")
    public R<AiResultVO> moodReport(@AuthenticationPrincipal LoginUser operator,
                                    @PathVariable @NotNull Long diaryId) {
        return R.ok(aiApplicationService.moodReport(operator, diaryId));
    }
}
