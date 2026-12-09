package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;

import java.util.regex.Pattern;

/**
 * 角色。
 *
 * <p>{@code code} 不是给人看的标签，它是 {@code @PreAuthorize} 里权限判断的依据
 * （{@code roles.contains("REVIEWER")}）。因此它的取值必须受控：大小写不一致或夹空格，
 * 会让"这个角色有权限"和"判断语句认为它有权限"变成两件对不上的事。
 * 所以新角色创建时统一大写并做格式校验，已存在的角色则<b>不允许改 code</b> ——
 * 改名只是换个标签，改 code 等于把所有引用它的判断悄悄作废。
 *
 * @param id      主键
 * @param code    角色编码，如 {@code USER} / {@code REVIEWER}，与 {@code sys_role.code} 一致
 * @param name    展示名
 * @param builtIn 是否内置角色，内置角色不允许改名或删除
 */
public record Role(Long id, String code, String name, boolean builtIn) {

    public static final String USER = "USER";
    public static final String REVIEWER = "REVIEWER";
    public static final String OPERATOR = "OPERATOR";
    public static final String ADMIN = "ADMIN";

    /** 3-30 位，字母开头，只允许大写字母、数字与下划线。列宽 50，留有余量。 */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{2,29}$");

    /** 与 {@code sys_role.name} 列宽一致。 */
    private static final int MAX_NAME_LENGTH = 50;

    public boolean isAdmin() {
        return ADMIN.equals(code);
    }

    /**
     * 新建自定义角色。
     *
     * <p>code 自动转大写并去空白，而不是"校验不过就报错"：
     * 用户输入 {@code content_editor}，想要的显然是 {@code CONTENT_EDITOR}。
     * 为大小写这种输入习惯把人拦下来，属于把实现细节的代价转嫁给使用者。
     */
    public static Role create(String code, String name) {
        String normalized = code == null ? "" : code.trim().toUpperCase();
        if (!CODE_PATTERN.matcher(normalized).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "角色编码需为 3-30 位、字母开头的大写字母、数字或下划线");
        }
        return new Role(null, normalized, requireName(name), false);
    }

    /** 改展示名。code 与内置标记原样保留。 */
    public Role rename(String name) {
        return new Role(id, code, requireName(name), builtIn);
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "角色名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "角色名称不能超过 " + MAX_NAME_LENGTH + " 个字符");
        }
        return trimmed;
    }
}
