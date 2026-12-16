package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.CommentVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.CommentApplicationService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评论管理接口（审核员 / 运营 / 管理员视角）。
 *
 * <p>只有一个写动作：隐藏违规评论。刻意不提供"恢复可见"——隐藏是处置结论，
 * 允许随意恢复就等于给"先违规再洗白"开后门。要纠错走数据订正，不是业务接口。
 *
 * <p>管理端列表能看到被隐藏的评论（含 status 筛选），供审核员复核处置是否恰当。
 */
@Tag(name = "评论管理", description = "查看全部评论（含隐藏）、隐藏违规评论")
@RestController
@RequestMapping("/api/admin/comments")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AdminCommentController {

    private final CommentApplicationService commentApplicationService;

    @Operation(summary = "评论列表（含隐藏）", description = "可按日记ID、状态筛选，时间倒序分页。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'comment:manage')")
    public R<PageResult<CommentVO>> list(
            @AuthenticationPrincipal LoginUser operator,
            @Parameter(description = "按日记ID筛选") @RequestParam(required = false) Long diaryId,
            @Parameter(description = "状态：VISIBLE/HIDDEN，不传表示全部")
            @RequestParam(required = false) String status,
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "20") int size) {
        return R.ok(commentApplicationService.listForManage(operator, diaryId, status, page, size));
    }

    @Operation(summary = "隐藏违规评论", description = "隐藏是终态，不能恢复；已隐藏的重复隐藏返回 409。")
    @PostMapping("/{id}/hide")
    @PreAuthorize("hasPermission(null, 'comment:manage')")
    @AuditLog(module = "评论管理", action = "隐藏评论")
    public R<CommentVO> hide(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(commentApplicationService.hide(operator, id));
    }
}
