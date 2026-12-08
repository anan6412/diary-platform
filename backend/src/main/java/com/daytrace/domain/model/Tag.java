package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;

import java.util.regex.Pattern;

/**
 * 标签（简单值对象）。
 *
 * <p>标签的增删改由运营维护，属于独立模块；日记这边只需要读取并按 ID 关联，
 * 因此这里刻意保持最小：没有状态、没有生命周期，只有一个名字和一个展示色。
 *
 * <p>虽然简单，改名与新建仍然在领域层做校验而不是只在 DTO 上挂注解：
 * 运营可能通过后台导入、初始化脚本等别的入口写标签，DTO 注解拦不住那些路径。
 * 这里的规则是最后一道防线。
 *
 * @param color     展示色值，形如 {@code #378ADD}，可空（前端会回落到默认色）
 * @param createdBy 创建人（运营账号 ID）；表上有外键，删掉账号后会置空
 */
public record Tag(
        Long id,
        String name,
        String color,
        Long createdBy
) {

    /** 与 {@code tag.name VARCHAR(30)} 对齐。 */
    private static final int MAX_NAME_LENGTH = 30;

    /** 只接受 {@code #RRGGBB} 六位十六进制，不接受颜色名与 rgba()，避免前端各自解析。 */
    private static final Pattern COLOR_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    /**
     * 新建标签。
     *
     * @param createdBy 创建人，由应用层从登录态取，不信任前端
     */
    public static Tag create(String name, String color, Long createdBy) {
        if (createdBy == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "创建人不能为空");
        }
        return new Tag(null, normalizeName(name), normalizeColor(color), createdBy);
    }

    /**
     * 改名 / 改色，返回新实例。
     *
     * <p>ID 与创建人不变：标签的归属不随改名转移。
     */
    public Tag rename(String name, String color) {
        return new Tag(id, normalizeName(name), normalizeColor(color), createdBy);
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "标签名不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "标签名不能超过 " + MAX_NAME_LENGTH + " 个字符");
        }
        return trimmed;
    }

    private static String normalizeColor(String color) {
        if (color == null || color.isBlank()) {
            return null;
        }
        String trimmed = color.trim();
        if (!COLOR_PATTERN.matcher(trimmed).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "颜色值需为 #RRGGBB 格式");
        }
        return trimmed.toUpperCase();
    }
}
