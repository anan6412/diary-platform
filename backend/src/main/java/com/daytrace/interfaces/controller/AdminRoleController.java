package com.daytrace.interfaces.controller;

import com.daytrace.application.dto.PermissionVO;
import com.daytrace.application.dto.RoleVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.RoleManagementService;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.dto.CreateRoleRequest;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.ReplacePermissionsRequest;
import com.daytrace.interfaces.dto.UpdateRoleRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色与权限接口（后台）。
 *
 * <p>权限矩阵页需要两个集合：全部权限点（行）× 全部角色及其已授权限（列）。
 * 这两个接口一次给全，前端不必为每个角色发一次请求。
 *
 * <p>「重设角色权限」是整个系统里权限最大的一步操作：一次提交能让某个角色下的所有用户
 * 同时获得或失去一类能力，而且会递增令牌版本让改动立即生效。它必须留审计 ——
 * 出问题时，"谁在什么时候把 {@code diary:takedown} 加给了 REVIEWER" 要能查到人。
 */
@Tag(name = "角色权限", description = "角色列表、权限点清单与角色授权调整")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class AdminRoleController {

    private final RoleManagementService roleManagementService;

    @Operation(summary = "角色列表（含已授权限 ID）",
            description = "分配角色与权限矩阵共用。也允许有 user:list 的运营查看，便于用户管理页展示角色下拉。")
    @GetMapping("/roles")
    @PreAuthorize("hasPermission(null, 'role:manage') or hasPermission(null, 'user:list')")
    public R<List<RoleVO>> roles() {
        return R.ok(roleManagementService.listRoles());
    }

    @Operation(summary = "全部权限点", description = "按模块分组展示用，前端据此渲染权限矩阵的行。")
    @GetMapping("/permissions")
    @PreAuthorize("hasPermission(null, 'permission:list') or hasPermission(null, 'role:manage')")
    public R<List<PermissionVO>> permissions() {
        return R.ok(roleManagementService.listPermissions());
    }

    @Operation(summary = "重设角色权限",
            description = "覆盖式提交。ADMIN 角色的权限集被锁定（系统兜底），其余内置角色可调整。"
                    + "改动会让该角色下所有用户的令牌失效，权限立即生效。")
    @PutMapping("/roles/{id}/permissions")
    @PreAuthorize("hasPermission(null, 'role:manage')")
    @AuditLog(module = "角色权限", action = "重设角色权限")
    public R<RoleVO> replacePermissions(@AuthenticationPrincipal LoginUser operator,
                                        @PathVariable Long id,
                                        @Valid @RequestBody ReplacePermissionsRequest request) {
        return R.ok(roleManagementService.replacePermissions(operator.id(), id, request.permissionIds()));
    }

    @Operation(summary = "新建角色",
            description = "新建的自定义角色不带任何权限，需要再调重设权限接口授权。"
                    + "编码自动转大写且创建后不可修改——它是权限判断的依据。")
    @PostMapping("/roles")
    @PreAuthorize("hasPermission(null, 'role:manage')")
    @AuditLog(module = "角色权限", action = "新建角色")
    public R<RoleVO> create(@AuthenticationPrincipal LoginUser operator,
                            @Valid @RequestBody CreateRoleRequest request) {
        return R.ok(roleManagementService.create(operator.id(), request.code(), request.name()));
    }

    @Operation(summary = "修改角色名称",
            description = "只改展示名，编码与内置标记保持不变。内置角色也允许改名。")
    @PutMapping("/roles/{id}")
    @PreAuthorize("hasPermission(null, 'role:manage')")
    @AuditLog(module = "角色权限", action = "修改角色名称")
    public R<RoleVO> rename(@AuthenticationPrincipal LoginUser operator,
                            @PathVariable Long id,
                            @Valid @RequestBody UpdateRoleRequest request) {
        return R.ok(roleManagementService.rename(operator.id(), id, request.name()));
    }

    @Operation(summary = "删除角色",
            description = "只能删自定义角色，且要求该角色下没有用户。ADMIN 与内置角色一律拒绝。")
    @DeleteMapping("/roles/{id}")
    @PreAuthorize("hasPermission(null, 'role:manage')")
    @AuditLog(module = "角色权限", action = "删除角色")
    public R<Void> delete(@AuthenticationPrincipal LoginUser operator, @PathVariable Long id) {
        roleManagementService.delete(operator.id(), id);
        return R.ok();
    }
}
