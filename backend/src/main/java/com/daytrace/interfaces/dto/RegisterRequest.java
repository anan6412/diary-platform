package com.daytrace.interfaces.dto;

import com.daytrace.interfaces.validation.PasswordStrength;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 注册请求。
 *
 * <p>校验分两层：这里的注解负责「格式」，{@code User#register} 负责「业务不变量」。
 * 两层都做不是重复，而是防止有人从别的入口（后台批量导入、定时任务）绕过接口层。
 */
@Schema(description = "注册请求")
public record RegisterRequest(

        @Schema(description = "登录名，3-20 位，字母开头", example = "alice", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{2,19}$",
                message = "用户名需为 3-20 位，以字母开头，只能包含字母、数字和下划线")
        String username,

        @Schema(description = "邮箱，可为空；填写时必须全局唯一", example = "alice@example.com")
        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱长度不能超过 100 个字符")
        String email,

        @Schema(description = "密码，8-20 位，必须含字母和数字", example = "User@123", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "密码不能为空")
        @PasswordStrength
        String password,

        @Schema(description = "昵称，可为空，默认取用户名", example = "小满")
        @Size(max = 50, message = "昵称长度不能超过 50 个字符")
        String nickname
) {
}
