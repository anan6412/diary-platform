package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.NotificationVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.service.NotificationApplicationService;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内通知接口（接收者视角）。
 *
 * <p>没有 POST：通知只能由系统生成，前端无法伪造一条"你中奖了"。
 *
 * <p>标已读的两个接口都不记审计日志。审计日志的价值在于"追溯谁改了什么"，
 * 而"某人看了自己的通知"既不改变任何业务数据、量又大，记进去只会把真正的
 * 写操作淹掉。判断标准是：<b>这个动作能不能造成需要事后追责的后果</b>。
 */
@Tag(name = "通知", description = "站内通知列表、未读数、标记已读")
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@Validated
@SecurityRequirement(name = "bearerAuth")
public class NotificationController {

    private final NotificationApplicationService notificationApplicationService;

    @Operation(summary = "我的通知", description = "按时间倒序；unreadOnly=true 只看未读。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'notification:read')")
    public R<PageResult<NotificationVO>> list(
            @AuthenticationPrincipal LoginUser operator,
            @Parameter(description = "页码，从 1 开始") @RequestParam(defaultValue = "1") @Min(1) int page,
            @Parameter(description = "每页条数，最大 100") @RequestParam(defaultValue = "10")
            @Min(1) @Max(100) int size,
            @Parameter(description = "只看未读，默认 false") @RequestParam(required = false) Boolean unreadOnly) {
        return R.ok(notificationApplicationService.listMine(operator, page, size, unreadOnly));
    }

    @Operation(summary = "未读数", description = "供顶部红点角标使用，只返回一个数字。")
    @GetMapping("/unread-count")
    @PreAuthorize("hasPermission(null, 'notification:read')")
    public R<Long> unreadCount(@AuthenticationPrincipal LoginUser operator) {
        return R.ok(notificationApplicationService.unreadCount(operator));
    }

    @Operation(summary = "标记单条已读", description = "重复调用不报错；别人的通知一律返回 40410。")
    @PutMapping("/{id}/read")
    @PreAuthorize("hasPermission(null, 'notification:read')")
    public R<Void> markRead(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        notificationApplicationService.markRead(operator, id);
        return R.ok();
    }

    @Operation(summary = "全部标为已读", description = "返回本次实际标记的条数；本来就没有未读时返回 0。")
    @PutMapping("/read-all")
    @PreAuthorize("hasPermission(null, 'notification:read')")
    public R<Integer> markAllRead(@AuthenticationPrincipal LoginUser operator) {
        return R.ok(notificationApplicationService.markAllRead(operator));
    }
}
