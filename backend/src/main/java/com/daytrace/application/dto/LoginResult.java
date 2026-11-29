package com.daytrace.application.dto;

/**
 * 登录结果：令牌 + 用户信息。
 *
 * <p>一次性返回，前端不必"先登录拿 token，再调 /me 拿用户信息"——省一次往返，
 * 也避免中间态（有 token 但还不知道自己是谁）导致的闪烁。
 *
 * @param token 访问令牌与刷新令牌
 * @param user  当前用户（含角色与权限码）
 */
public record LoginResult(TokenPair token, MeVO user) {
}
