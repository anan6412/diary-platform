package com.daytrace.interfaces.controller;

import com.daytrace.application.command.RegisterCommand;
import com.daytrace.application.service.AuthApplicationService;
import com.daytrace.interfaces.dto.R;
import com.daytrace.interfaces.dto.RegisterRequest;
import com.daytrace.interfaces.dto.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口。
 *
 * <p>控制器只做三件事：接参、交给应用服务、包装响应。不写 if/else 业务判断，
 * 这样任何一条规则的变更都不会逼着你改控制器。
 */
@Tag(name = "认证", description = "注册与账号可用性校验")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthApplicationService authApplicationService;

    @Operation(summary = "注册新用户",
            description = "注册成功后自动绑定 USER 角色。用户名与邮箱需全局唯一，密码需 8-20 位且含字母和数字。")
    @PostMapping("/register")
    public R<UserVO> register(@Valid @RequestBody RegisterRequest request) {
        RegisterCommand command = new RegisterCommand(
                request.username(), request.email(), request.password(), request.nickname());
        return R.ok(authApplicationService.register(command));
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
}
