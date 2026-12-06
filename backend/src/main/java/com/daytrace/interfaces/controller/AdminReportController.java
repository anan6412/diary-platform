package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.ReportVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.ReportHandleService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.HandleReportRequest;
import com.daytrace.interfaces.dto.R;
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
 * 举报处理接口（审核员 / 管理员）。
 *
 * <p>路径前缀只是归类，真正的拦截在方法上的 {@code @PreAuthorize}：
 * {@code report:read:all} 看队列，{@code report:handle} 下结论。
 * 看和判分开，是为了让"只能看不能判"的观察角色（例如运营实习）也能进队列。
 *
 * <p><b>判定结论同时记两处</b>：{@code report} 表记"这单怎么判的"，审计日志记
 * "谁判的、有没有顺手把日记下架"。期末评审问"运营能不能偷偷删别人日记"时，
 * 这两条记录就是答案。
 */
@Tag(name = "举报处理", description = "举报队列、判定成立/驳回、联动下架")
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AdminReportController {

    private final ReportHandleService reportHandleService;

    @Operation(summary = "举报队列", description = "不传状态时默认只看待处理，按提交时间正序。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'report:read:all')")
    public R<PageResult<ReportVO>> queue(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") @Min(1) int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10")
            @Min(1) @Max(100) int size,
            @Parameter(description = "状态：PENDING/ACCEPTED/REJECTED，不传默认 PENDING")
            @RequestParam(required = false) String status) {
        return R.ok(reportHandleService.queue(page, size, status));
    }

    @Operation(summary = "举报详情", description = "含被举报日记的标题、当前状态与同篇待处理数量。")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'report:read:all')")
    public R<ReportVO> detail(@PathVariable Long id) {
        return R.ok(reportHandleService.detail(id));
    }

    @Operation(summary = "判定成立",
            description = "处理说明必填；takedown=true 时联动下架，需要额外的 diary:takedown 权限。")
    @PostMapping("/{id}/accept")
    @PreAuthorize("hasPermission(null, 'report:handle')")
    @AuditLog(module = "举报处理", action = "判定成立")
    public R<ReportVO> accept(@AuthenticationPrincipal LoginUser operator,
                              @PathVariable Long id,
                              @Valid @RequestBody HandleReportRequest request) {
        return R.ok(reportHandleService.accept(operator, id, request.remark(), request.takedownRequested()));
    }

    @Operation(summary = "判定驳回", description = "处理说明必填，不会影响被举报日记。")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasPermission(null, 'report:handle')")
    @AuditLog(module = "举报处理", action = "判定驳回")
    public R<ReportVO> reject(@AuthenticationPrincipal LoginUser operator,
                              @PathVariable Long id,
                              @Valid @RequestBody HandleReportRequest request) {
        return R.ok(reportHandleService.reject(operator, id, request.remark()));
    }
}
