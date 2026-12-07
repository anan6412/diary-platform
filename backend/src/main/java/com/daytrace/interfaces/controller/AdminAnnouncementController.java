package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.AnnouncementVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.AnnouncementService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.CreateAnnouncementRequest;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.UpdateAnnouncementRequest;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公告管理接口（运营 / 管理员）。
 *
 * <p><b>读写统一要求 {@code announcement:manage}。</b>
 * 最初读接口用的是 {@code announcement:read}，但那个码已授予 USER 角色（前台看公告要用），
 * 结果是任何登录用户都能调管理端列表、按 {@code status=OFFLINE} 筛出已下线公告，
 * 与前端路由「管理页要求 manage」的守卫也对不上。
 * 项目里 {@code diary:read:all}、{@code report:read:all} 都是给管理端单独发的码，
 * 这里没有引入新码，直接把读也收到 manage 上：播种数据里只有 OPERATOR 与 ADMIN 持有它。
 *
 * <p>所有写操作标注 {@code @AuditLog}，写入 {@code sys_operation_log}：
 * 公告是平台对外发声，谁在什么时候发了/撤了什么，必须可追溯。
 */
@Tag(name = "公告管理", description = "发布、编辑、置顶、下线、软删除")
@RestController
@RequestMapping("/api/admin/announcements")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class AdminAnnouncementController {

    private final AnnouncementService announcementService;

    @Operation(summary = "公告管理列表", description = "包含已下线公告；可按状态、置顶位、标题关键字筛选。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    public R<PageResult<AnnouncementVO>> list(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @Parameter(description = "PUBLISHED / OFFLINE，不传表示不限")
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean pinnedOnly,
            @RequestParam(required = false) String keyword) {
        return R.ok(announcementService.adminList(page, size, status, pinnedOnly, keyword));
    }

    @Operation(summary = "公告管理详情", description = "可查看已下线公告的完整内容。")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    public R<AnnouncementVO> detail(@PathVariable Long id) {
        return R.ok(announcementService.adminDetail(id));
    }

    @Operation(summary = "发布公告", description = "发布人取当前登录用户，新公告默认不置顶。")
    @PostMapping
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    @AuditLog(module = "公告", action = "发布公告")
    public R<AnnouncementVO> create(@AuthenticationPrincipal LoginUser operator,
                                    @Valid @RequestBody CreateAnnouncementRequest request) {
        return R.ok(announcementService.create(operator, request.title(), request.content()));
    }

    @Operation(summary = "修改公告", description = "只改标题与正文，状态和置顶位不受影响。")
    @PutMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    @AuditLog(module = "公告", action = "修改公告")
    public R<AnnouncementVO> update(@PathVariable Long id,
                                    @Valid @RequestBody UpdateAnnouncementRequest request) {
        return R.ok(announcementService.update(id, request.title(), request.content()));
    }

    @Operation(summary = "置顶", description = "已下线的公告不能置顶，会返回 409。")
    @PostMapping("/{id}/pin")
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    @AuditLog(module = "公告", action = "置顶公告")
    public R<AnnouncementVO> pin(@PathVariable Long id) {
        return R.ok(announcementService.pin(id));
    }

    @Operation(summary = "取消置顶")
    @PostMapping("/{id}/unpin")
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    @AuditLog(module = "公告", action = "取消置顶")
    public R<AnnouncementVO> unpin(@PathVariable Long id) {
        return R.ok(announcementService.unpin(id));
    }

    @Operation(summary = "下线", description = "下线后前台不可见，并自动取消置顶。")
    @PostMapping("/{id}/offline")
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    @AuditLog(module = "公告", action = "下线公告")
    public R<AnnouncementVO> offline(@PathVariable Long id) {
        return R.ok(announcementService.offline(id));
    }

    @Operation(summary = "重新发布", description = "下线公告重新对前台可见，不自动恢复置顶。")
    @PostMapping("/{id}/republish")
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    @AuditLog(module = "公告", action = "重新发布公告")
    public R<AnnouncementVO> republish(@PathVariable Long id) {
        return R.ok(announcementService.republish(id));
    }

    @Operation(summary = "软删除", description = "记录留库可追溯，前台与管理端都不再可见。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'announcement:manage')")
    @AuditLog(module = "公告", action = "删除公告")
    public R<Void> delete(@PathVariable Long id) {
        announcementService.delete(id);
        return R.ok();
    }
}
