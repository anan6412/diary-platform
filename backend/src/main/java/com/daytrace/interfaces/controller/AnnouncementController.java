package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.AnnouncementVO;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.AnnouncementService;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公告前台接口。
 *
 * <p>只提供读，且列表与详情都强制"已发布"：
 * 下线公告即使猜到 ID 也读不到内容，不会出现"列表没有但直连 URL 能看"的漏口。
 *
 * <p>{@code announcement:read} 已授予 USER/REVIEWER/OPERATOR/ADMIN，
 * 登录用户都能看公告；未登录访问由 SecurityConfig 的统一规则挡在门外。
 */
@Tag(name = "公告", description = "前台公告列表与详情")
@RestController
@RequestMapping("/api/announcements")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AnnouncementController {

    private final AnnouncementService announcementService;

    @Operation(summary = "公告列表", description = "置顶优先，同组按发布时间倒序；只返回已发布公告。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'announcement:read')")
    public R<PageResult<AnnouncementVO>> list(
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") @Min(1) int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10")
            @Min(1) @Max(100) int size) {
        return R.ok(announcementService.publishedList(page, size));
    }

    @Operation(summary = "置顶公告", description = "只取已发布且置顶的公告，用于首页公告条。")
    @GetMapping("/pinned")
    @PreAuthorize("hasPermission(null, 'announcement:read')")
    public R<PageResult<AnnouncementVO>> pinned(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return R.ok(announcementService.pinnedList(page, size));
    }

    @Operation(summary = "公告详情", description = "已下线的公告按不存在处理，返回 404。")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'announcement:read')")
    public R<AnnouncementVO> detail(@PathVariable Long id) {
        return R.ok(announcementService.detail(id));
    }
}
