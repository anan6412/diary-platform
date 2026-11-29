package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 登录请求。
 *
 * <p>密码这里**不加**强度校验：强度是注册时的事。登录只需要"非空"，
 * 否则一旦将来收紧密码策略，老用户会被自己的旧密码挡在门外。
 */
@Schema(description = "登录请求")
public record LoginRequest(

        @Schema(description = "登录名", example = "alice", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "用户名不能为空")
        String username,

        @Schema(description = "密码", example = "User@123", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "密码不能为空")
        String password
) {
}
