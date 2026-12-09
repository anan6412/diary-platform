package com.daytrace.interfaces.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * 修改用户资料请求（后台与自助共用）。
 *
 * <p>只能改昵称和邮箱：
 * <ul>
 *   <li><b>用户名</b>是登录凭据与审计日志里的人类可读标识，改了会让历史记录对不上人；</li>
 *   <li><b>密码</b>有独立接口，走的是"必须验证原密码"的另一条路径；</li>
 *   <li><b>状态与角色</b>涉及权限，各自有专门的接口与更严格的约束。</li>
 * </ul>
 *
 * <p>邮箱传空字符串表示清空。
 */
@Schema(description = "修改用户资料")
public record UpdateUserRequest(

        @Schema(description = "昵称；为空则回落到用户名", example = "小满")
        @Size(max = 50, message = "昵称长度不能超过 50 个字符")
        String nickname,

        @Schema(description = "邮箱；传空字符串表示清空", example = "alice@example.com")
        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱长度不能超过 100 个字符")
        String email
) {
}
