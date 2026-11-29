package com.daytrace.application.command;

/**
 * 登录命令。
 *
 * @param username 登录名
 * @param password 明文密码，仅在内存中与哈希比对，不落库、不进日志
 */
public record LoginCommand(String username, String password) {
}
