package com.daytrace.domain.service;

/**
 * 密码哈希器（领域服务接口）。
 *
 * <p>定义在领域层、实现在基础设施层，目的有二：
 * <ol>
 *   <li>应用层不必 import {@code org.springframework.security.crypto.password.PasswordEncoder}，
 *       领域知识不被框架绑死；</li>
 *   <li>单元测试可以注入一个确定性实现（例如固定加盐），不用真的跑 BCrypt 十轮迭代。</li>
 * </ol>
 */
public interface PasswordHasher {

    /**
     * 编码明文密码。
     *
     * @return 可直接入库的哈希串（BCrypt 形如 {@code $2b$10$...}）
     */
    String encode(String rawPassword);

    /**
     * 校验明文与哈希是否匹配。
     *
     * <p>实现必须是恒定时间比较，防止通过响应耗时逐字节爆破。
     */
    boolean matches(String rawPassword, String encodedPassword);
}
