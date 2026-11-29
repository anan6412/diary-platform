package com.daytrace.application.command;

/**
 * 注册命令。
 *
 * <p>应用层的入参不直接用 HTTP DTO：DTO 带 Swagger 注解与校验注解，属于接口层契约；
 * 命令对象只携带"这次操作需要什么"，换一个入口（例如后台批量导入）也能复用服务。
 *
 * @param username 登录名
 * @param email    邮箱，可为空
 * @param password 明文密码，仅在本次调用内存中存在，编码后立即丢弃
 * @param nickname 昵称，可为空（默认与用户名一致）
 */
public record RegisterCommand(String username, String email, String password, String nickname) {
}
