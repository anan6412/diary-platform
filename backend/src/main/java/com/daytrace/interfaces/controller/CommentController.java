package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.CommentVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.CommentApplicationService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.annotation.RateLimit;
import com.daytrace.interfaces.dto.CreateCommentRequest;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评论接口（读者视角）。
 *
 * <p>列表、发表、删除三个动作。删除的归属规则在应用层把关：
 * 评论人或日记作者本人可删，其余 403。审核员想处置别人的评论要走管理端的"隐藏"，
 * 那会留处置痕迹 —— 直接删除会连同证据一起抹掉。
 */
@Tag(name = "评论", description = "评论他人公开日记、查看评论、删除自己的评论")
@RestController
@RequestMapping("/api/comments")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class CommentController {

    private final CommentApplicationService commentApplicationService;

    @Operation(summary = "发表评论", description = "只能评论已公开且未收回的日记。")
    @PostMapping
    @PreAuthorize("hasPermission(null, 'comment:create')")
    @AuditLog(module = "评论", action = "发表评论")
    @RateLimit(key = "comment:create", limit = 30, windowSeconds = 3600,
            message = "评论发得太频繁，请稍后再试")
    public R<CommentVO> create(@AuthenticationPrincipal LoginUser operator,
                               @Valid @RequestBody CreateCommentRequest request) {
        return R.ok(commentApplicationService.create(operator, request.diaryId(), request.content()));
    }

    @Operation(summary = "某篇日记的评论", description = "只看可见评论，按时间倒序，分页。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'diary:read:public')")
    public R<PageResult<CommentVO>> listByDiary(
            @AuthenticationPrincipal LoginUser operator,
            @Parameter(description = "日记ID", required = true) @RequestParam Long diaryId,
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "20") int size) {
        return R.ok(commentApplicationService.listByDiary(operator, diaryId, page, size));
    }

    @Operation(summary = "删除评论", description = "评论人或日记作者本人可删，其余返回 403。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'comment:delete:own')")
    @AuditLog(module = "评论", action = "删除评论")
    public R<Void> delete(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        commentApplicationService.delete(operator, id);
        return R.ok();
    }
}
