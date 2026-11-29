package com.daytrace.application.port;

import com.daytrace.application.dto.TokenPair;

/**
 * 令牌签发端口。
 *
 * <p>应用层只声明"我需要签发一对令牌""我需要读懂一个令牌"，不关心是 JWT、
 * 还是把随机串存进 Redis。实现方在基础设施层（当前为 {@code JwtTokenProvider}）。
 * 这是六边形架构里"端口与适配器"的最小例子，答辩若问"你的分层怎么证明不是只分了目录"，
 * 从这一对接口讲起。
 */
public interface TokenIssuer {

    TokenPair issue(TokenPayload payload);

    /**
     * 校验并解析令牌。
     *
     * @throws com.daytrace.domain.exception.BusinessException 签名错误、签发者不符、已过期时抛 401
     */
    ParsedToken parse(String token);
}
