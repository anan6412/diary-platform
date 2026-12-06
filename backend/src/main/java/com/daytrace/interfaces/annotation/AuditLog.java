package com.daytrace.interfaces.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要写入操作审计日志的接口方法。
 *
 * <p>只有<b>写操作</b>需要标注：读操作数量大、价值低，全记会让日志表迅速变成几百万行，
 * 反而查不出问题。真正需要追溯的是"谁在什么时候改了/删了什么"。
 *
 * <p>注解放在 {@code interfaces} 层而不是 {@code domain}：它描述的是"这个 HTTP 入口
 * 需要在审计里留一笔"，属于接口层的契约，领域模型不该知道自己被审计。
 *
 * <p><b>为什么用注解而不是拦截 URL：</b>URL 规则只能表达"这个路径要记"，表达不了
 * "这一步具体做了什么"。{@code module="日记"} + {@code action="审核驳回"} 是给管理员
 * 看的业务语言，从 {@code POST /api/admin/diaries/12/reject} 反推不出来。
 *
 * @see com.daytrace.infrastructure.audit.OperationLogAspect
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {

    /**
     * 业务模块，写入 {@code sys_operation_log.module}，管理端按它分组筛选。
     * 取值保持短而稳定，例如「认证」「日记」「审核」「举报」「用户管理」「角色权限」。
     */
    String module();

    /**
     * 动作描述，写入 {@code sys_operation_log.action}，是给人看的一句话，
     * 例如「登录」「新建日记」「审核驳回」「禁用账号」。
     */
    String action();
}
