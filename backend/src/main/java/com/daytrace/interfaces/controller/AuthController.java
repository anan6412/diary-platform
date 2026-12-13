package com.daytrace.interfaces.controller;

import com.daytrace.application.command.LoginCommand;
import com.daytrace.application.command.RegisterCommand;
import com.daytrace.application.dto.LoginResult;
import com.daytrace.application.dto.MeVO;
import com.daytrace.application.dto.PermissionsVO;
import com.daytrace.application.dto.TokenPair;
import com.daytrace.application.dto.UserVO;
import com.daytrace.application.query.LoginUser;
import com.daytrace.application.service.AuthApplicationService;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.interfaces.annotation.AuditLog;
import com.daytrace.interfaces.annotation.RateLimit;
import com.daytrace.interfaces.dto.ChangePasswordRequest;
import com.daytrace.interfaces.dto.LoginRequest;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.RefreshTokenRequest;
import com.daytrace.interfaces.dto.RegisterRequest;
import com.daytrace.interfaces.dto.UpdateUserRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口。
 *
 * <p>控制器只做三件事：接参、交给应用服务、包装响应。不写 if/else 业务判断，
 * 这样任何一条规则的变更都不会逼着你改控制器。
 *
 * <p><b>这里的审计注解是本项目最有价值的一批</b>：登录失败不抛到用户界面上报错就完了，
 * 它会被记成 {@code success = 0}，带上 IP 和时间。连续失败、异地登录、暴力破解
 * 全靠这些记录才能事后追查。注册也记 —— 否则批量注册垃圾账号没有痕迹。
 */
@Tag(name = "认证", description = "注册、登录、刷新令牌、登出与当前用户")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthApplicationService authApplicationService;

    @Operation(summary = "注册新用户",
            description = "注册成功后自动绑定 USER 角色。用户名与邮箱需全局唯一，密码需 8-20 位且含字母和数字。")
    @PostMapping("/register")
    @AuditLog(module = "认证", action = "注册")
    public R<UserVO> register(@Valid @RequestBody RegisterRequest request) {
        RegisterCommand command = new RegisterCommand(
                request.username(), request.email(), request.password(), request.nickname());
        return R.ok(authApplicationService.register(command));
    }

    @Operation(summary = "登录",
            description = "返回访问令牌与刷新令牌。连续失败 5 次锁定账号 15 分钟；"
                    + "用户不存在与密码错误返回同一个错误码，避免用户名枚举。")
    @PostMapping("/login")
    @AuditLog(module = "认证", action = "登录")
    @RateLimit(key = "auth:login", limit = 10, windowSeconds = 60, dimension = RateLimit.Dimension.IP,
            message = "登录尝试过于频繁，请稍后再试")
    public R<LoginResult> login(@Valid @RequestBody LoginRequest request) {
        return R.ok(authApplicationService.login(
                new LoginCommand(request.username(), request.password())));
    }

    @Operation(summary = "刷新访问令牌",
            description = "刷新令牌一次性使用：换成功后旧令牌立即作废，重放会失败。")
    @PostMapping("/refresh")
    @AuditLog(module = "认证", action = "刷新令牌")
    public R<TokenPair> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return R.ok(authApplicationService.refresh(request.refreshToken()));
    }

    @Operation(summary = "退出登录",
            description = "把当前令牌加入 Redis 黑名单。此后拿它调用任何接口都会返回 401，"
                    + "仅在前端删除 token 是不够的。",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/logout")
    @AuditLog(module = "认证", action = "退出登录")
    public R<Void> logout(@AuthenticationPrincipal LoginUser loginUser) {
        authApplicationService.logout(loginUser);
        return R.ok();
    }

    @Operation(summary = "当前登录用户",
            description = "返回最新的昵称、角色与权限码，用于前端刷新页面后恢复状态。",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/me")
    public R<MeVO> me(@AuthenticationPrincipal LoginUser loginUser) {
        if (loginUser == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return R.ok(authApplicationService.currentUser(loginUser.id()));
    }

    @Operation(summary = "当前用户权限码",
            description = "只返回角色与权限码，供前端路由守卫在页面切换时刷新按钮级权限。"
                    + "载荷比 /me 小，且同样回源数据库，不读令牌里的旧快照。",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/me/permissions")
    public R<PermissionsVO> myPermissions(@AuthenticationPrincipal LoginUser loginUser) {
        if (loginUser == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return R.ok(authApplicationService.permissionsOf(loginUser.id()));
    }

    @Operation(summary = "校验用户名是否可用", description = "供注册表单实时提示，true 表示可注册")
    @GetMapping("/username-available")
    public R<Boolean> usernameAvailable(@RequestParam String username) {
        return R.ok(authApplicationService.isUsernameAvailable(username));
    }

    @Operation(summary = "校验邮箱是否可用", description = "供注册表单实时提示，true 表示可注册")
    @GetMapping("/email-available")
    public R<Boolean> emailAvailable(@RequestParam String email) {
        return R.ok(authApplicationService.isEmailAvailable(email));
    }

    @Operation(summary = "修改密码",
            description = "需提供原密码。新密码需 8-20 位且含字母和数字，且不能与原密码相同。"
                    + "修改成功后当前令牌立即失效，必须用新密码重新登录。",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/password")
    @AuditLog(module = "认证", action = "修改密码")
    public R<Void> changePassword(@AuthenticationPrincipal LoginUser loginUser,
                                  @Valid @RequestBody ChangePasswordRequest request) {
        authApplicationService.changePassword(loginUser, request.oldPassword(), request.newPassword());
        return R.ok();
    }

    @Operation(summary = "修改个人资料",
            description = "只能改自己的昵称与邮箱。用户名是登录凭据不可改；密码走 /password 接口。"
                    + "返回最新的用户信息，前端可直接覆盖本地状态。",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/profile")
    @AuditLog(module = "认证", action = "修改个人资料")
    public R<MeVO> updateProfile(@AuthenticationPrincipal LoginUser loginUser,
                                 @Valid @RequestBody UpdateUserRequest request) {
        if (loginUser == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return R.ok(authApplicationService.updateProfile(loginUser, request.nickname(), request.email()));
    }
}
