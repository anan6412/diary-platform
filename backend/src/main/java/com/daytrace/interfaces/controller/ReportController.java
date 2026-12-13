package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.ReportVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.ReportApplicationService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.annotation.RateLimit;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.SubmitReportRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
 * 举报接口（举报人视角）。
 *
 * <p>写操作只有"提交"一个 —— 举报是单向行为，提交后不能撤回也不能修改。
 * 这是刻意的：可撤回的举报等于可用来威胁作者（"给我点赞否则我撤诉"）。
 *
 * <p>提交举报会留审计记录。它和使用者看到的行为流（{@code report} 表）不是一回事：
 * 后者记举报内容与处理结论，前者记"谁在什么时间从哪个 IP 发的"，
 * 用来识别"一个人开五个小号连续举报同一篇"这类行为。
 */
@Tag(name = "举报", description = "举报他人公开日记、查看自己的举报进度")
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class ReportController {

    private final ReportApplicationService reportApplicationService;

    @Operation(summary = "提交举报",
            description = "只能举报他人已公开的日记；同一篇只能举报一次，重复提交返回 40906。")
    @PostMapping
    @PreAuthorize("hasPermission(null, 'report:create')")
    @AuditLog(module = "举报", action = "提交举报")
    @RateLimit(key = "report:create", limit = 10, windowSeconds = 86400,
            message = "今天提交的举报有点多，明天再来吧")
    public R<ReportVO> file(@AuthenticationPrincipal LoginUser operator,
                            @Valid @RequestBody SubmitReportRequest request) {
        return R.ok(reportApplicationService.file(operator, request.diaryId(), request.reason()));
    }

    @Operation(summary = "我的举报", description = "按提交时间倒序，含处理状态与处理说明。")
    @GetMapping("/mine")
    @PreAuthorize("hasPermission(null, 'report:read:own')")
    public R<PageResult<ReportVO>> mine(
            @AuthenticationPrincipal LoginUser operator,
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") @Min(1) int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10")
            @Min(1) @Max(100) int size,
            @Parameter(description = "状态：PENDING/ACCEPTED/REJECTED，不传表示全部")
            @RequestParam(required = false) String status) {
        return R.ok(reportApplicationService.listMine(operator, page, size, status));
    }

    @Operation(summary = "举报详情", description = "只能查看自己提交的举报。")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'report:read:own')")
    public R<ReportVO> detail(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(reportApplicationService.detail(operator, id));
    }
}
