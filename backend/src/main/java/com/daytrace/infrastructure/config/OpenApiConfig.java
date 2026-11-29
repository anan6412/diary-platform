package com.daytrace.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI（Swagger UI）配置。
 *
 * <p>声明 Bearer 认证方案后，Swagger UI 右上角会出现 Authorize 按钮，
 * 填入登录拿到的 accessToken 就能直接调试需要鉴权的接口——验收演示时不必再手动拼 header。
 *
 * <p>提示里写明"不要加 Bearer 前缀"：Swagger 会自动补，多打一次就变成
 * {@code Bearer Bearer xxx}，这是个很常见的踩坑点。
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI diaryOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("日迹 Diary Platform API")
                        .version("1.0.0")
                        .description("""
                                前后端分离日记平台。

                                **调试步骤**
                                1. 调 `POST /api/auth/login`，用演示账号登录（admin / Admin@123）
                                2. 复制返回的 `accessToken`
                                3. 点右上角 **Authorize**，粘贴 token（不需要加 `Bearer ` 前缀）
                                4. 之后即可调用需要鉴权的接口
                                """))
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME_NAME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("填入 accessToken，不要加 Bearer 前缀")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
