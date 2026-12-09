package com.daytrace.interfaces.dto;

import com.daytrace.interfaces.validation.PasswordStrength;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 管理员新建用户请求。
 *
 * <p>与自助注册的区别只有一处：可以顺手指定角色。这既是便利也是风险 ——
 * 能调这个接口的人已经持有 {@code user:manage}，而 {@code user:manage} 本身
 * 比"创建管理员"低一档（理论上运营也能被授予）。因此角色分配留了
 * "只能分配已存在的角色"的校验，且整个过程记审计：谁在几点创建了一个管理员，
 * 必须事后可查。
 *
 * <p>密码由管理员设定，首次登录后建议自行修改 —— 系统不存明文，管理员也无从得知用户改成了什么。
 */
@Schema(description = "新建用户")
public record CreateUserRequest(

        @Schema(description = "登录名，3-20 位，字母开头", example = "david", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{2,19}$",
                message = "用户名需为 3-20 位，以字母开头，只能包含字母、数字和下划线")
        String username,

        @Schema(description = "邮箱，可为空；填写时必须全局唯一", example = "david@example.com")
        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱长度不能超过 100 个字符")
        String email,

        @Schema(description = "初始密码，8-20 位，必须含字母和数字", example = "Init@1234",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "密码不能为空")
        @PasswordStrength
        String password,

        @Schema(description = "昵称，可为空，默认取用户名", example = "大卫")
        @Size(max = 50, message = "昵称长度不能超过 50 个字符")
        String nickname,

        @Schema(description = "初始角色主键；为空时默认分配 USER 角色", example = "[1]")
        List<Long> roleIds
) {
}
