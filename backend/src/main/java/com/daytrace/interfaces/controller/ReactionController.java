package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.ReactionResultVO;
import com.daytrace.application.dto.ReactionStatsVO;
import com.daytrace.application.dto.ReactionVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.ReactionApplicationService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.annotation.RateLimit;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.ReactionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 点赞与收藏接口。
 *
 * <p>三个动作：toggle（点赞/收藏/取消）、看某篇日记的互动统计、看"我的"列表。
 * 归属校验（不能给自己互动、只能看自己的列表）都在应用层把关，
 * 前端隐藏按钮不算数 —— 直接调接口也会被拒绝。
 */
@Tag(name = "点赞与收藏", description = "对公开日记点赞/收藏、查看互动统计与我的列表")
@RestController
@RequestMapping("/api/reactions")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class ReactionController {

    private final ReactionApplicationService reactionApplicationService;

    @Operation(summary = "点赞或收藏", description = "toggle 语义：再点一次取消。只能对他人已公开日记操作。")
    @PostMapping
    @PreAuthorize("hasPermission(null, 'reaction:create')")
    @AuditLog(module = "互动", action = "点赞/收藏")
    @RateLimit(key = "reaction:create", limit = 60, windowSeconds = 3600,
            message = "互动操作太频繁，请稍后再试")
    public R<ReactionResultVO> toggle(@AuthenticationPrincipal LoginUser operator,
                                      @Valid @RequestBody ReactionRequest request) {
        return R.ok(reactionApplicationService.toggle(operator, request.diaryId(), request.type()));
    }

    @Operation(summary = "某篇日记的互动统计", description = "点赞数、收藏数，以及当前用户是否已互动。")
    @GetMapping("/stats/{diaryId}")
    @PreAuthorize("hasPermission(null, 'diary:read:public')")
    public R<ReactionStatsVO> stats(@AuthenticationPrincipal LoginUser operator,
                                    @Parameter(description = "日记 ID", required = true) @PathVariable Long diaryId) {
        return R.ok(reactionApplicationService.statsOfDiary(operator, diaryId));
    }

    @Operation(summary = "我的点赞/收藏", description = "分页，可按 type 筛选 LIKE/FAVORITE，不传表示全部。")
    @GetMapping("/mine")
    @PreAuthorize("hasPermission(null, 'reaction:read:own')")
    public R<PageResult<ReactionVO>> listMine(
            @AuthenticationPrincipal LoginUser operator,
            @Parameter(description = "类型 LIKE/FAVORITE，不传查全部") @RequestParam(required = false) String type,
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "20") int size) {
        return R.ok(reactionApplicationService.listMine(operator, type, page, size));
    }
}
