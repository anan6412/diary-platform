package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.RoleVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.UserListItem;
import com.daytrace.application.query.UserListQuery;
import com.daytrace.application.service.UserManagementService;
import com.daytrace.interfaces.dto.AssignRolesRequest;
import com.daytrace.interfaces.dto.ChangeStatusRequest;
import com.daytrace.interfaces.dto.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户管理接口（后台）。
 *
 * <p>权限写在方法上，而不是把 {@code /api/admin/**} 整段交给某个 URL 规则：
 * 同一个控制器里，"看列表"是 {@code user:list}、"改状态"是 {@code user:manage}，
 * 两者必须能分开授权（运营可以查、但不能改）。URL 级规则做不到这种粒度。
 *
 * <p>{@code @PreAuthorize} 的失败由 {@code GlobalExceptionHandler} 转成 403 JSON，
 * 前端不需要处理 302 跳转。
 */
@Tag(name = "用户管理", description = "后台用户列表、状态变更、解锁与角色分配")
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class AdminUserController {

    private final UserManagementService userManagementService;

    @Operation(summary = "分页查询用户",
            description = "支持用户名/昵称/邮箱模糊搜索、状态过滤与角色过滤。角色过滤使用子查询，不影响分页总数。")
    @GetMapping
    @PreAuthorize("hasPermission(null, 'user:list')")
    public R<PageResult<UserListItem>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String role) {
        return R.ok(userManagementService.list(UserListQuery.of(page, size, keyword, status, role)));
    }

    @Operation(summary = "用户详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'user:list')")
    public R<UserListItem> detail(@PathVariable Long id) {
        return R.ok(userManagementService.detail(id));
    }

    @Operation(summary = "启用 / 禁用账号",
            description = "禁用会同时递增令牌版本，使该用户手里的令牌立刻失效。"
                    + "不能禁用自己，也不能禁用最后一个可用管理员。")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    public R<UserListItem> changeStatus(@AuthenticationPrincipal LoginUser operator,
                                        @PathVariable Long id,
                                        @Valid @RequestBody ChangeStatusRequest request) {
        return R.ok(userManagementService.changeStatus(operator.id(), id, request.enabled()));
    }

    @Operation(summary = "手动解锁", description = "清零失败计数并解除时间锁定，用户无需等待锁定到期。")
    @PostMapping("/{id}/unlock")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    public R<UserListItem> unlock(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(userManagementService.unlock(operator.id(), id));
    }

    @Operation(summary = "分配角色",
            description = "覆盖式分配。角色变更会递增令牌版本，权限立即生效——"
                    + "否则被降级的用户还能凭旧令牌继续使用原有权限。")
    @PutMapping("/{id}/roles")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    public R<UserListItem> assignRoles(@AuthenticationPrincipal LoginUser operator,
                                       @PathVariable Long id,
                                       @Valid @RequestBody AssignRolesRequest request) {
        return R.ok(userManagementService.assignRoles(operator.id(), id, request.roleIds()));
    }

    @Operation(summary = "角色列表", description = "分配角色时的下拉数据源，含每个角色的已授权限 ID。")
    @GetMapping("/roles")
    @PreAuthorize("hasPermission(null, 'user:manage') or hasPermission(null, 'role:manage')")
    public R<List<RoleVO>> roles() {
        return R.ok(userManagementService.listRoles());
    }
}
