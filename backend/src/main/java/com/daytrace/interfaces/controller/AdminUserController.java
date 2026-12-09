package com.daytrace.interfaces.controller;

import com.daytrace.application.query.LoginUser;
import com.daytrace.application.query.PageResult;
import com.daytrace.application.query.UserListItem;
import com.daytrace.application.query.UserListQuery;
import com.daytrace.application.service.UserManagementService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.AssignRolesRequest;
import com.daytrace.interfaces.dto.ChangeStatusRequest;
import com.daytrace.interfaces.dto.CreateUserRequest;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.UpdateUserRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 *
 * <p><b>这三个写接口是越权的重灾区</b>，因此全部记审计：禁用账号、解锁、改角色
 * 都能直接改变一个人的权限，出了问题必须能回答"是谁在几点动的手"。
 * 注意"尝试越权"同样会留痕（记为失败），这是审计日志相对业务表最大的价值。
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

    @Operation(summary = "新建用户",
            description = "用户名与邮箱唯一；未指定角色时默认分配 USER。密码由管理员设定，"
                    + "系统只存 BCrypt 哈希，事后无人能查回明文。")
    @PostMapping
    @PreAuthorize("hasPermission(null, 'user:manage')")
    @AuditLog(module = "用户管理", action = "新建用户")
    public R<UserListItem> create(@AuthenticationPrincipal LoginUser operator,
                                  @Valid @RequestBody CreateUserRequest request) {
        return R.ok(userManagementService.create(operator.id(), request.username(), request.email(),
                request.password(), request.nickname(), request.roleIds()));
    }

    @Operation(summary = "修改用户资料",
            description = "只能改昵称与邮箱。用户名是登录凭据与审计日志里的标识，密码走独立接口。")
    @PutMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    @AuditLog(module = "用户管理", action = "修改用户资料")
    public R<UserListItem> update(@AuthenticationPrincipal LoginUser operator,
                                  @PathVariable Long id,
                                  @Valid @RequestBody UpdateUserRequest request) {
        return R.ok(userManagementService.update(operator.id(), id, request.nickname(), request.email()));
    }

    @Operation(summary = "删除用户",
            description = "逻辑删除，账号记录保留以维持日记与审计日志的可追溯性。"
                    + "不能删自己，也不能删最后一个可用管理员。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    @AuditLog(module = "用户管理", action = "删除用户")
    public R<Void> delete(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        userManagementService.delete(operator.id(), id);
        return R.ok();
    }

    @Operation(summary = "启用 / 禁用账号",
            description = "禁用会同时递增令牌版本，使该用户手里的令牌立刻失效。"
                    + "不能禁用自己，也不能禁用最后一个可用管理员。")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    @AuditLog(module = "用户管理", action = "变更账号状态")
    public R<UserListItem> changeStatus(@AuthenticationPrincipal LoginUser operator,
                                        @PathVariable Long id,
                                        @Valid @RequestBody ChangeStatusRequest request) {
        return R.ok(userManagementService.changeStatus(operator.id(), id, request.enabled()));
    }

    @Operation(summary = "手动解锁", description = "清零失败计数并解除时间锁定，用户无需等待锁定到期。")
    @PostMapping("/{id}/unlock")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    @AuditLog(module = "用户管理", action = "解锁账号")
    public R<UserListItem> unlock(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        return R.ok(userManagementService.unlock(operator.id(), id));
    }

    @Operation(summary = "分配角色",
            description = "覆盖式分配。角色变更会递增令牌版本，权限立即生效——"
                    + "否则被降级的用户还能凭旧令牌继续使用原有权限。")
    @PutMapping("/{id}/roles")
    @PreAuthorize("hasPermission(null, 'user:manage')")
    @AuditLog(module = "用户管理", action = "分配角色")
    public R<UserListItem> assignRoles(@AuthenticationPrincipal LoginUser operator,
                                       @PathVariable Long id,
                                       @Valid @RequestBody AssignRolesRequest request) {
        return R.ok(userManagementService.assignRoles(operator.id(), id, request.roleIds()));
    }
}
