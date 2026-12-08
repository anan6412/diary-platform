package com.daytrace.interfaces.dto;

import com.daytrace.interfaces.validation.PasswordStrength;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 修改密码请求体。
 *
 * <p>要求原密码不是形式主义：它的作用是"拿到登录态的人无法悄悄改掉密码"。
 * 只靠令牌就能改密的话，一次 XSS 偷到的 access token 就足以把账号锁死，
 * 而账号主人下次登录时会发现密码不对，却查不到是谁改的。
 *
 * <p>新密码复用注册时的 {@code @PasswordStrength}（8-20 位、含字母和数字），
 * 避免两条路径的强度标准不一致——"注册时要求复杂、改密时能设成 123456"是常见漏洞。
 */
@Schema(description = "修改密码")
public record ChangePasswordRequest(

        @Schema(description = "当前密码", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "原密码不能为空")
        String oldPassword,

        @Schema(description = "新密码，8-20 位，必须含字母和数字", example = "NewPass123",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "新密码不能为空")
        @PasswordStrength
        String newPassword
) {
}
