package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.DiaryAuditRecordVO;
import com.daytrace.application.dto.DiaryDetailVO;
import com.daytrace.application.dto.DiarySummaryVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.DiaryAuditService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.AuditDecisionRequest;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 日记审核接口（审核员 / 管理员）。
 *
 * <p>路径上放在 {@code /api/admin} 下，但权限并不依赖路径前缀 ——
 * 前缀只是给人看的归类，真正拦住请求的是方法上的 {@code @PreAuthorize}。
 * 这样即使有人把 URL 规则改错，接口本身依然是安全的。
 *
 * <p>审核动作不接受目标作者参数："审谁的"由 {@code id} 指向的日记决定，
 * 多一个参数就多一处可以伪造的地方。
 *
 * <p><b>审核动作的审计是双重留痕</b>：业务侧 {@code diary_audit_record} 记状态流转，
 * 操作侧 {@code sys_operation_log} 记"谁点了通过、从哪个 IP、带了什么意见"。
 * 前者给作者看进度，后者给管理员查人，两者用途不同，不能互相替代 ——
 * 业务流水可以被逻辑删除连带影响，审计日志不会。
 */
@Tag(name = "日记审核", description = "待审队列、通过/驳回/下架、审核流水")
@RestController
@RequestMapping("/api/admin/diaries")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class AdminDiaryController {

    private final DiaryAuditService diaryAuditService;

    @Operation(summary = "待审队列", description = "只含 PENDING，按提交时间正序（先来先审）。")
    @GetMapping("/pending")
    @PreAuthorize("hasPermission(null, 'diary:read:all')")
    public R<PageResult<DiarySummaryVO>> pending(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "标题/正文关键词") @RequestParam(required = false) String keyword) {
        return R.ok(diaryAuditService.pendingQueue(page, size, keyword));
    }

    @Operation(summary = "审核台详情", description = "返回正文、标签与当前操作人可执行的动作。")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'diary:read:all')")
    public R<DiaryDetailVO> detail(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(diaryAuditService.detail(operator, id));
    }

    @Operation(summary = "审核通过", description = "待审核 → 已发布。意见可空。")
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasPermission(null, 'diary:audit')")
    @AuditLog(module = "审核", action = "审核通过")
    public R<DiaryDetailVO> approve(@AuthenticationPrincipal LoginUser operator,
                                    @PathVariable Long id,
                                    @Valid @RequestBody(required = false) AuditDecisionRequest request) {
        return R.ok(diaryAuditService.approve(operator, id, remarkOf(request)));
    }

    @Operation(summary = "审核驳回", description = "待审核 → 已驳回，理由必填。")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasPermission(null, 'diary:audit')")
    @AuditLog(module = "审核", action = "审核驳回")
    public R<DiaryDetailVO> reject(@AuthenticationPrincipal LoginUser operator,
                                   @PathVariable Long id,
                                   @Valid @RequestBody(required = false) AuditDecisionRequest request) {
        return R.ok(diaryAuditService.reject(operator, id, remarkOf(request)));
    }

    @Operation(summary = "强制下架", description = "已发布 → 已下架（终态），需 diary:takedown 权限。")
    @PostMapping("/{id}/takedown")
    @PreAuthorize("hasPermission(null, 'diary:takedown')")
    @AuditLog(module = "审核", action = "强制下架")
    public R<DiaryDetailVO> takedown(@AuthenticationPrincipal LoginUser operator,
                                     @PathVariable Long id,
                                     @Valid @RequestBody(required = false) AuditDecisionRequest request) {
        return R.ok(diaryAuditService.takedown(operator, id, remarkOf(request)));
    }

    @Operation(summary = "审核流水", description = "按时间正序，前端直接渲染成时间线。")
    @GetMapping("/{id}/audit-records")
    @PreAuthorize("hasPermission(null, 'diary:read:all')")
    public R<List<DiaryAuditRecordVO>> auditRecords(@PathVariable Long id) {
        return R.ok(diaryAuditService.records(id));
    }

    private static String remarkOf(AuditDecisionRequest request) {
        return request == null ? null : request.remark();
    }
}
