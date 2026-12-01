package com.daytrace.application.service;

import com.daytrace.application.dto.RoleVO;
import com.daytrace.application.port.SessionInvalidator;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Permission;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.repository.PermissionRepository;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 角色权限用例测试。
 *
 * <p>关键断言只有一条：权限改完之后，该角色下所有用户的令牌必须被批量作废。
 * 少了这一步，权限回收就是"看起来生效了、实际没生效"。
 */
@ExtendWith(MockitoExtension.class)
class RoleManagementServiceTest {

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PermissionRepository permissionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SessionInvalidator sessionInvalidator;

    private RoleManagementService service;

    @BeforeEach
    void setUp() {
        service = new RoleManagementService(roleRepository, permissionRepository,
                userRepository, sessionInvalidator);
    }

    @Test
    @DisplayName("角色不存在应返回 404 语义")
    void replace_permissions_should_fail_when_role_missing() {
        when(roleRepository.findById(99L)).thenReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.replacePermissions(1L, 99L, List.of()));

        assertEquals(ErrorCode.ROLE_NOT_FOUND, e.getErrorCode());
    }

    @Test
    @DisplayName("ADMIN 角色的权限集不允许修改")
    void replace_permissions_should_protect_admin_role() {
        when(roleRepository.findById(4L)).thenReturn(Optional.of(
                new Role(4L, "ADMIN", "超级管理员", true)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.replacePermissions(1L, 4L, List.of(1L)));

        assertEquals(ErrorCode.BUILT_IN_ROLE_PROTECTED, e.getErrorCode());
        verify(roleRepository, never()).replacePermissions(eq(4L), anyList());
    }

    @Test
    @DisplayName("不存在的权限点应被拒绝")
    void replace_permissions_should_reject_unknown_permission() {
        when(roleRepository.findById(1L)).thenReturn(Optional.of(
                new Role(1L, "USER", "普通用户", true)));
        when(permissionRepository.findAll()).thenReturn(List.of(
                new Permission(1L, "diary:create", "创建日记", "diary")));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.replacePermissions(1L, 1L, List.of(1L, 88L)));

        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        verify(roleRepository, never()).replacePermissions(eq(1L), anyList());
    }

    @Test
    @DisplayName("正常改权限：落库、批量作废该角色用户令牌")
    void replace_permissions_should_invalidate_all_users_of_role() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(
                new Role(2L, "REVIEWER", "内容审核员", true)));
        when(permissionRepository.findAll()).thenReturn(List.of(
                new Permission(7L, "diary:audit", "审核日记", "diary")));
        when(userRepository.bumpTokenVersionByRoleId(2L)).thenReturn(List.of(5L, 6L));
        when(roleRepository.findPermissionIdsByRoleId(2L)).thenReturn(List.of(7L));

        RoleVO result = service.replacePermissions(1L, 2L, List.of(7L));

        verify(roleRepository).replacePermissions(2L, List.of(7L));
        verify(sessionInvalidator).invalidateAll(5L);
        verify(sessionInvalidator).invalidateAll(6L);
        assertEquals(List.of(7L), result.permissionIds());
        assertEquals("REVIEWER", result.code());
    }

    @Test
    @DisplayName("权限点重复提交应去重后再落库")
    void replace_permissions_should_deduplicate() {
        when(roleRepository.findById(1L)).thenReturn(Optional.of(
                new Role(1L, "USER", "普通用户", true)));
        when(permissionRepository.findAll()).thenReturn(List.of(
                new Permission(1L, "diary:create", "创建日记", "diary")));
        when(userRepository.bumpTokenVersionByRoleId(1L)).thenReturn(List.of());
        when(roleRepository.findPermissionIdsByRoleId(1L)).thenReturn(List.of(1L));

        service.replacePermissions(1L, 1L, List.of(1L, 1L, 1L));

        verify(roleRepository).replacePermissions(1L, List.of(1L));
    }

    @Test
    @DisplayName("角色列表应把权限 ID 合并进来（一次查询取全）")
    void list_roles_should_merge_permission_ids() {
        when(roleRepository.findAll()).thenReturn(List.of(
                new Role(1L, "USER", "普通用户", true),
                new Role(2L, "REVIEWER", "内容审核员", true)));
        Mockito.when(roleRepository.findPermissionIdsByRoleIds(anyList()))
                .thenReturn(java.util.Map.of(1L, List.of(1L, 2L), 2L, List.of(1L, 2L, 3L)));

        List<RoleVO> roles = service.listRoles();

        assertEquals(2, roles.size());
        assertEquals(2, roles.get(0).permissionIds().size());
        assertEquals(3, roles.get(1).permissionIds().size());
    }
}
