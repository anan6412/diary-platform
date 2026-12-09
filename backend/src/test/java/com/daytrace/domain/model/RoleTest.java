package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 角色领域测试。
 *
 * <p>只盯一件事：{@code code} 是权限判断的依据，所以它必须被规范化并校验。
 * 一个 {@code reviewer}（小写）入库后，{@code hasRole('REVIEWER')} 永远为假 ——
 * 这种"看起来建成功了、实际一点权限都没有"的问题，最难排查。
 */
class RoleTest {

    @Test
    @DisplayName("新建：编码自动转大写并去空白")
    void create_normalizesCode() {
        Role role = Role.create("  content_editor  ", "内容编辑");

        assertNull(role.id());
        assertEquals("CONTENT_EDITOR", role.code());
        assertEquals("内容编辑", role.name());
        assertFalse(role.builtIn());
    }

    @Test
    @DisplayName("新建：编码以数字开头、含空格或中文都拒绝")
    void create_rejectsBadCode() {
        for (String bad : new String[]{"1EDITOR", "CONTENT EDITOR", "内容编辑", "AB", null, ""}) {
            BusinessException e = assertThrows(BusinessException.class,
                    () -> Role.create(bad, "名称"), "应拒绝：" + bad);
            assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        }
    }

    @Test
    @DisplayName("新建：名称不能为空，且超长截不住时直接拒绝")
    void create_validatesName() {
        assertThrows(BusinessException.class, () -> Role.create("EDITOR", "  "));
        assertThrows(BusinessException.class, () -> Role.create("EDITOR", "名".repeat(51)));
        assertEquals(50, Role.create("EDITOR", "名".repeat(50)).name().length());
    }

    @Test
    @DisplayName("改名：只换展示名，编码与内置标记不动")
    void rename_keepsCodeAndBuiltIn() {
        Role updated = new Role(2L, "REVIEWER", "内容审核员", true).rename("  审核员  ");

        assertEquals(2L, updated.id());
        assertEquals("REVIEWER", updated.code());
        assertEquals("审核员", updated.name());
        assertEquals(true, updated.builtIn());
    }

    @Test
    @DisplayName("isAdmin 只认 ADMIN 编码")
    void isAdmin() {
        assertEquals(true, new Role(4L, "ADMIN", "超级管理员", true).isAdmin());
        assertEquals(false, new Role(1L, "USER", "普通用户", true).isAdmin());
    }
}
