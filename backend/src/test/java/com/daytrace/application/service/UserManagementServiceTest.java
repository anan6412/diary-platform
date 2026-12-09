package com.daytrace.application.service;

import com.daytrace.application.port.SessionInvalidator;
import com.daytrace.application.query.UserListItem;
import com.daytrace.application.query.UserQueryPort;
import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import com.daytrace.domain.model.Role;
import com.daytrace.domain.model.User;
import com.daytrace.domain.model.UserStatus;
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.domain.repository.UserRepository;
import com.daytrace.domain.service.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户管理用例测试。
 *
 * <p>重点覆盖三条"会把系统搞坏"的规则：禁用自己、禁用最后一个管理员、改自己的角色。
 * 这三条一旦漏测，出问题的代价不是报个错，而是没人能再进后台。
 */
@ExtendWith(MockitoExtension.class)
class UserManagementServiceTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuv";

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private UserQueryPort userQueryPort;

    @Mock
    private SessionInvalidator sessionInvalidator;

    @Mock
    private PasswordHasher passwordHasher;

    private UserManagementService service;

    @BeforeEach
    void setUp() {
        service = new UserManagementService(userRepository, roleRepository, userQueryPort,
                sessionInvalidator, passwordHasher);
    }

    private static User user(Long id, UserStatus status, int tokenVersion) {
        return User.restore(id, "bob", "bob@example.com", HASH, "鲍勃", status, 0, null, tokenVersion);
    }

    private static UserListItem item(Long id, String status) {
        return new UserListItem(id, "bob", "bob@example.com", "鲍勃", status, false, 0, List.of("USER"), null, null);
    }

    /* ---------------- 启用 / 禁用 ---------------- */

    @Test
    @DisplayName("禁用自己应被拒绝")
    void change_status_should_reject_disabling_self() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.changeStatus(5L, 5L, false));

        assertEquals(ErrorCode.CANNOT_OPERATE_SELF, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("禁用他人：落库为 DISABLED 且令牌版本 +1，并清理版本缓存")
    void change_status_should_disable_and_bump_token_version() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 3)));
        when(userRepository.findRoleCodesByUserId(5L)).thenReturn(List.of("USER"));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userQueryPort.findDetail(5L)).thenReturn(Optional.of(item(5L, "DISABLED")));

        service.changeStatus(1L, 5L, false);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals(UserStatus.DISABLED, captor.getValue().getStatus());
        assertEquals(4, captor.getValue().getTokenVersion());
        verify(sessionInvalidator).invalidateAll(5L);
    }

    @Test
    @DisplayName("重复禁用应幂等：不再落库、不再递增版本")
    void change_status_should_be_idempotent() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.DISABLED, 4)));
        when(userQueryPort.findDetail(5L)).thenReturn(Optional.of(item(5L, "DISABLED")));

        service.changeStatus(1L, 5L, false);

        verify(userRepository, never()).save(any());
        verify(sessionInvalidator, never()).invalidateAll(any());
    }

    @Test
    @DisplayName("禁用最后一个可用管理员应被拒绝")
    void change_status_should_protect_last_admin() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));
        when(userRepository.findRoleCodesByUserId(5L)).thenReturn(List.of("ADMIN", "USER"));
        when(userQueryPort.countUsableAdminsExcluding(5L)).thenReturn(0L);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.changeStatus(1L, 5L, false));

        assertEquals(ErrorCode.LAST_ADMIN_PROTECTED, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    /* ---------------- 解锁 ---------------- */

    @Test
    @DisplayName("解锁应清零失败计数并清除锁定时间")
    void unlock_should_clear_lock_and_counter() {
        User locked = User.restore(5L, "bob", "bob@example.com", HASH, "鲍勃",
                UserStatus.ACTIVE, 4, LocalDateTime.now().plusMinutes(10), 2);
        when(userRepository.findById(5L)).thenReturn(Optional.of(locked));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userQueryPort.findDetail(5L)).thenReturn(Optional.of(item(5L, "ACTIVE")));

        service.unlock(1L, 5L);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals(0, captor.getValue().getFailedLoginCount());
        assertNull(captor.getValue().getLockedUntil());
    }

    /* ---------------- 角色分配 ---------------- */

    @Test
    @DisplayName("修改自己的角色应被拒绝")
    void assign_roles_should_reject_self() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.assignRoles(1L, 1L, List.of(1L)));

        assertEquals(ErrorCode.CANNOT_OPERATE_SELF, e.getErrorCode());
        verify(userRepository, never()).assignRoles(any(), anyList());
    }

    @Test
    @DisplayName("角色列表为空应被拒绝")
    void assign_roles_should_require_at_least_one_role() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.assignRoles(1L, 5L, List.of()));

        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
    }

    @Test
    @DisplayName("不存在的角色应被拒绝")
    void assign_roles_should_reject_unknown_role() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));
        when(roleRepository.findAll()).thenReturn(List.of(new Role(1L, "USER", "普通用户", true)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.assignRoles(1L, 5L, List.of(99L)));

        assertEquals(ErrorCode.ROLE_NOT_FOUND, e.getErrorCode());
        verify(userRepository, never()).assignRoles(any(), anyList());
    }

    @Test
    @DisplayName("正常分配角色：落库、递增令牌版本、清理缓存")
    void assign_roles_should_persist_and_invalidate() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 2)));
        when(roleRepository.findAll()).thenReturn(List.of(
                new Role(1L, "USER", "普通用户", true),
                new Role(4L, "ADMIN", "超级管理员", true)));
        when(userRepository.findRoleCodesByUserId(5L)).thenReturn(List.of("USER"));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userQueryPort.findDetail(5L)).thenReturn(Optional.of(item(5L, "ACTIVE")));

        service.assignRoles(1L, 5L, List.of(1L, 4L));

        verify(userRepository).assignRoles(eq(5L), eq(List.of(1L, 4L)));
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals(3, captor.getValue().getTokenVersion());
        verify(sessionInvalidator).invalidateAll(5L);
    }

    @Test
    @DisplayName("把最后一个管理员降为普通用户应被拒绝")
    void assign_roles_should_protect_last_admin() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));
        when(roleRepository.findAll()).thenReturn(List.of(
                new Role(1L, "USER", "普通用户", true),
                new Role(4L, "ADMIN", "超级管理员", true)));
        when(userRepository.findRoleCodesByUserId(5L)).thenReturn(List.of("ADMIN"));
        when(userQueryPort.countUsableAdminsExcluding(5L)).thenReturn(0L);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.assignRoles(1L, 5L, List.of(1L)));

        assertEquals(ErrorCode.LAST_ADMIN_PROTECTED, e.getErrorCode());
    }

    @Test
    @DisplayName("查询不存在的用户应返回 404 语义")
    void detail_should_throw_when_user_missing() {
        when(userQueryPort.findDetail(99L)).thenReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class, () -> service.detail(99L));

        assertEquals(ErrorCode.USER_NOT_FOUND, e.getErrorCode());
    }

    /* ---------------- 新建用户 ---------------- */

    @Test
    @DisplayName("新建用户：密码以哈希入库，未指定角色时默认 USER")
    void create_hashesPasswordAndDefaultsToUserRole() {
        when(userRepository.existsByUsername("david")).thenReturn(false);
        when(userRepository.existsByEmail("david@example.com")).thenReturn(false);
        when(passwordHasher.encode("Init@1234")).thenReturn("HASHED");
        when(userRepository.save(any())).thenAnswer(invocation -> {
            User pending = invocation.getArgument(0);
            return User.restore(99L, pending.getUsername(), pending.getEmail(), pending.getPasswordHash(),
                    pending.getNickname(), pending.getStatus(), 0, null, 0);
        });
        when(roleRepository.findAll()).thenReturn(List.of(new Role(1L, "USER", "普通用户", true)));
        when(userQueryPort.findDetail(99L)).thenReturn(Optional.of(item(99L, "ACTIVE")));

        service.create(1L, "david", "david@example.com", "Init@1234", "大卫", null);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals("HASHED", captor.getValue().getPasswordHash());
        assertEquals("大卫", captor.getValue().getNickname());
        // 默认角色不是"没有角色"：空角色账号登录后每个接口都 403，看起来像系统坏了
        verify(userRepository).assignRoles(99L, List.of(1L));
    }

    @Test
    @DisplayName("新建用户：用户名重复直接拒绝，且不落库")
    void create_rejectsDuplicateUsername() {
        when(userRepository.existsByUsername("bob")).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.create(1L, "bob", null, "Init@1234", null, null));

        assertEquals(ErrorCode.USERNAME_EXISTS, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("新建用户：邮箱重复直接拒绝")
    void create_rejectsDuplicateEmail() {
        when(userRepository.existsByUsername("david")).thenReturn(false);
        when(userRepository.existsByEmail("bob@example.com")).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.create(1L, "david", "bob@example.com", "Init@1234", null, null));

        assertEquals(ErrorCode.EMAIL_EXISTS, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("新建用户：指定的角色不存在应被拒绝")
    void create_rejectsUnknownRole() {
        when(userRepository.existsByUsername("david")).thenReturn(false);
        when(passwordHasher.encode("Init@1234")).thenReturn("HASHED");
        when(userRepository.save(any())).thenReturn(user(99L, UserStatus.ACTIVE, 0));
        when(roleRepository.findAll()).thenReturn(List.of(new Role(1L, "USER", "普通用户", true)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.create(1L, "david", null, "Init@1234", null, List.of(77L)));

        assertEquals(ErrorCode.ROLE_NOT_FOUND, e.getErrorCode());
        verify(userRepository, never()).assignRoles(any(), anyList());
    }

    /* ---------------- 修改资料 ---------------- */

    @Test
    @DisplayName("修改资料：邮箱被别人占用时拒绝")
    void update_rejectsEmailTakenByOthers() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.update(1L, 5L, "新昵称", "taken@example.com"));

        assertEquals(ErrorCode.EMAIL_EXISTS, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("修改资料：邮箱没变时不查重，不会被自己拦住")
    void update_sameEmailSkipsDuplicateCheck() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));
        when(userQueryPort.findDetail(5L)).thenReturn(Optional.of(item(5L, "ACTIVE")));

        service.update(1L, 5L, "新昵称", "bob@example.com");

        verify(userRepository, never()).existsByEmail("bob@example.com");
        verify(userRepository).save(any());
    }

    /* ---------------- 删除用户 ---------------- */

    @Test
    @DisplayName("删除用户：不能删自己")
    void delete_rejectsSelf() {
        BusinessException e = assertThrows(BusinessException.class, () -> service.delete(5L, 5L));

        assertEquals(ErrorCode.CANNOT_OPERATE_SELF, e.getErrorCode());
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除用户：先清角色关联再逻辑删除，并让令牌立即失效")
    void delete_clearsRolesAndInvalidatesSessions() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, UserStatus.ACTIVE, 0)));
        when(userRepository.findRoleCodesByUserId(5L)).thenReturn(List.of("USER"));

        service.delete(1L, 5L);

        verify(userRepository).assignRoles(5L, List.of());
        verify(userRepository).deleteById(5L);
        verify(sessionInvalidator).invalidateAll(5L);
    }

    @Test
    @DisplayName("删除用户：最后一个可用管理员受保护")
    void delete_protectsLastAdmin() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, UserStatus.ACTIVE, 0)));
        when(userRepository.findRoleCodesByUserId(1L)).thenReturn(List.of("ADMIN"));
        when(userQueryPort.countUsableAdminsExcluding(1L)).thenReturn(0L);

        BusinessException e = assertThrows(BusinessException.class, () -> service.delete(9L, 1L));

        assertEquals(ErrorCode.LAST_ADMIN_PROTECTED, e.getErrorCode());
        verify(userRepository, never()).deleteById(any());
    }
}
