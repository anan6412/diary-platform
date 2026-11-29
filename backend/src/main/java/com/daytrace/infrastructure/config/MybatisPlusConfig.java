package com.daytrace.infrastructure.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置。
 *
 * <p>分页插件必须显式注册，否则 {@code Page} 查询会退化成全表扫描后在内存里截断——
 * 数据量小时看不出问题，一旦日记上万条就是性能事故。这里指定 MySQL 方言，
 * 让插件生成 {@code LIMIT} 而不是内存分页。
 *
 * <p>{@code maxLimit} 兜住 {@code pageSize=999999} 这类恶意请求，防止有人一次拉全表。
 */
@Configuration
public class MybatisPlusConfig {

    private static final long MAX_PAGE_SIZE = 100L;

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        pagination.setMaxLimit(MAX_PAGE_SIZE);
        pagination.setOverflow(false);

        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }
}
