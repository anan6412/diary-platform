package com.daytrace.application.service;

import com.daytrace.application.command.LoginCommand;
import com.daytrace.application.command.RegisterCommand;
import com.daytrace.application.dto.LoginResult;
import com.daytrace.application.dto.MeVO;
import com.daytrace.application.dto.PermissionsVO;
import com.daytrace.application.dto.TokenPair;
import com.daytrace.application.dto.UserVO;
import com.daytrace.application.port.ParsedToken;
import com.daytrace.application.port.TokenIssuer;
import com.daytrace.application.port.TokenPayload;
import com.daytrace.application.port.TokenRevocation;
import com.daytrace.application.query.LoginUser;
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

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 认证用例测试。
 *
 * <p>重点不是"能登录"，而是几条**失败路径必须长得一模一样**：
 * 用户名不存在与密码错误返回同一个 401，否则等于免费提供一个用户名枚举接口；
 * 锁定判断发生在验密码之前，否则响应时间会泄露密码对不对。
 *
 * <p>刷新令牌的几个分支同样关键：用访问令牌去刷新、用已作废的 jti 去刷新、
 * 用旧版本号去刷新，三者都必须被挡住，否则"一次性令牌 + 版本失效"就只是文档里的说法。
 */
@ExtendWith(MockitoExtension.class)
class AuthApplicationServiceTest {

    private static final Long USER_ID = 7L;
    private static final String HASH = "$2b$10$abcdefghijklmnopqrstuv";

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordHasher passwordHasher;

    @Mock
    private TokenIssuer tokenIssuer;

    @Mock
    private TokenRevocation tokenRevocation;

    @Mock
    private LoginAttemptRecorder loginAttemptRecorder;

    private AuthApplicationService service;

    @BeforeEach
    void setUp() {
        service = new AuthApplicationService(userRepository, roleRepository, passwordHasher,
                tokenIssuer, tokenRevocation, loginAttemptRecorder);
    }

    /* ---------------- 注册 ---------------- */

    @Test
    @DisplayName("注册成功：编码密码、绑定默认角色、返回不含密码的视图")
    void registerAssignsDefaultRole() {
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordHasher.encode("User@123")).thenReturn(HASH);
        when(userRepository.save(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), USER_ID));
        when(roleRepository.findByCode(Role.USER))
                .thenReturn(Optional.of(new Role(1L, Role.USER, "普通用户", true)));

        UserVO vo = service.register(new RegisterCommand("alice", "alice@example.com", "User@123", null));

        assertEquals(USER_ID, vo.id());
        assertEquals("alice", vo.username());
        assertEquals(List.of(Role.USER), vo.roles());
        verify(userRepository).assignRoles(USER_ID, List.of(1L));
    }

    @Test
    @DisplayName("注册时用户名已存在：409，且不落库")
    void registerRejectsDuplicateUsername() {
        when(userRepository.existsByUsername("alice")).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class, () -> service.register(
                new RegisterCommand("alice", "alice@example.com", "User@123", null)));
        assertEquals(ErrorCode.USERNAME_EXISTS, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("注册时邮箱已存在：409")
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class, () -> service.register(
                new RegisterCommand("alice", "alice@example.com", "User@123", null)));
        assertEquals(ErrorCode.EMAIL_EXISTS, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("用户名全是空白：当成缺失处理，400 而不是让它走到领域层")
    void registerRejectsBlankUsername() {
        BusinessException e = assertThrows(BusinessException.class, () -> service.register(
                new RegisterCommand("   ", "alice@example.com", "User@123", null)));
        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("系统缺少默认角色 USER：500，提示去执行初始化脚本")
    void registerFailsWhenDefaultRoleMissing() {
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordHasher.encode("User@123")).thenReturn(HASH);
        when(userRepository.save(any())).thenAnswer(invocation -> withId(invocation.getArgument(0), USER_ID));
        when(roleRepository.findByCode(Role.USER)).thenReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class, () -> service.register(
                new RegisterCommand("alice", "alice@example.com", "User@123", null)));
        assertEquals(ErrorCode.INTERNAL_ERROR, e.getErrorCode());
        verify(userRepository, never()).assignRoles(anyLong(), any());
    }

    /* ---------------- 登录 ---------------- */

    @Test
    @DisplayName("登录成功：失败计数归零、记录登录时间、签发双令牌")
    void loginSuccessResetsCounters() {
        User user = activeUser();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(passwordHasher.matches("User@123", HASH)).thenReturn(true);
        when(userRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findRoleCodesByUserId(USER_ID)).thenReturn(List.of(Role.USER));
        when(userRepository.findPermissionCodesByUserId(USER_ID)).thenReturn(List.of("diary:create"));
        when(tokenIssuer.issue(any())).thenReturn(TokenPair.of("access", "refresh", 7200));

        LoginResult result = service.login(new LoginCommand("alice", "User@123"));

        assertEquals("access", result.token().accessToken());
        assertEquals("Bearer", result.token().tokenType());
        assertEquals(List.of("diary:create"), result.user().permissions());

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertEquals(0, saved.getValue().getFailedLoginCount());
        verify(userRepository).updateLastLoginAt(eq(USER_ID), any());
        verify(loginAttemptRecorder, never()).recordFailure(any());
    }

    @Test
    @DisplayName("登录名带空格：先 trim 再查库")
    void loginTrimsUsername() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(activeUser()));
        when(passwordHasher.matches("User@123", HASH)).thenReturn(true);
        when(userRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findRoleCodesByUserId(USER_ID)).thenReturn(List.of(Role.USER));
        when(userRepository.findPermissionCodesByUserId(USER_ID)).thenReturn(List.of());
        when(tokenIssuer.issue(any())).thenReturn(TokenPair.of("a", "r", 100));

        service.login(new LoginCommand("  alice  ", "User@123"));

        verify(userRepository).findByUsername("alice");
    }

    @Test
    @DisplayName("用户不存在与密码错误返回同一个错误码")
    void loginHidesWhetherUserExists() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        BusinessException notFound = assertThrows(BusinessException.class,
                () -> service.login(new LoginCommand("ghost", "whatever")));

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(activeUser()));
        when(passwordHasher.matches("wrong", HASH)).thenReturn(false);
        BusinessException wrongPassword = assertThrows(BusinessException.class,
                () -> service.login(new LoginCommand("alice", "wrong")));

        assertEquals(ErrorCode.BAD_CREDENTIALS, notFound.getErrorCode());
        assertEquals(ErrorCode.BAD_CREDENTIALS, wrongPassword.getErrorCode());
    }

    @Test
    @DisplayName("密码错误：用独立事务记录失败次数，且不保存登录成功态")
    void loginFailureRecordsAttempt() {
        User user = activeUser();
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(passwordHasher.matches("wrong", HASH)).thenReturn(false);

        assertThrows(BusinessException.class, () -> service.login(new LoginCommand("alice", "wrong")));

        verify(loginAttemptRecorder).recordFailure(user);
        verify(userRepository, never()).save(any());
        verify(userRepository, never()).updateLastLoginAt(anyLong(), any());
    }

    @Test
    @DisplayName("锁定在验密码之前判断：锁定期内不跑 BCrypt 比对")
    void loginChecksLockBeforePassword() {
        User locked = User.restore(USER_ID, "alice", "alice@example.com", HASH, "Alice",
                UserStatus.ACTIVE, 3, java.time.LocalDateTime.now().plusMinutes(10), 0);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(locked));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.login(new LoginCommand("alice", "User@123")));

        assertEquals(ErrorCode.ACCOUNT_LOCKED, e.getErrorCode());
        verify(passwordHasher, never()).matches(any(), any());
    }

    @Test
    @DisplayName("禁用账号：403，且不去验密码")
    void loginRejectsDisabledAccount() {
        User disabled = User.restore(USER_ID, "alice", "alice@example.com", HASH, "Alice",
                UserStatus.DISABLED, 0, null, 2);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(disabled));

        assertEquals(ErrorCode.ACCOUNT_DISABLED, assertThrows(BusinessException.class,
                () -> service.login(new LoginCommand("alice", "User@123"))).getErrorCode());
        verify(passwordHasher, never()).matches(any(), any());
    }

    @Test
    @DisplayName("密码为 null：直接 401，不查库")
    void loginRejectsNullPassword() {
        assertEquals(ErrorCode.BAD_CREDENTIALS, assertThrows(BusinessException.class,
                () -> service.login(new LoginCommand("alice", null))).getErrorCode());
        verifyNoInteractions(userRepository);
    }

    /* ---------------- 刷新令牌 ---------------- */

    @Test
    @DisplayName("刷新成功：旧 jti 立刻作废，按最新权限签发新令牌")
    void refreshRotatesRefreshToken() {
        when(tokenIssuer.parse("refresh-old")).thenReturn(parsed(true, 0, "jti-old", 3000L));
        when(tokenRevocation.isRevoked("jti-old")).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(userRepository.findRoleCodesByUserId(USER_ID)).thenReturn(List.of(Role.USER));
        when(userRepository.findPermissionCodesByUserId(USER_ID)).thenReturn(List.of("diary:create"));
        when(tokenIssuer.issue(any())).thenReturn(TokenPair.of("access-new", "refresh-new", 7200));

        TokenPair pair = service.refresh("refresh-old");

        assertEquals("access-new", pair.accessToken());
        verify(tokenRevocation).revoke("jti-old", 3000L);

        ArgumentCaptor<TokenPayload> payload = ArgumentCaptor.forClass(TokenPayload.class);
        verify(tokenIssuer).issue(payload.capture());
        assertEquals(USER_ID, payload.getValue().userId());
        assertEquals(0, payload.getValue().tokenVersion());
    }

    @Test
    @DisplayName("刷新令牌为空：401")
    void refreshRejectsBlankToken() {
        assertEquals(ErrorCode.UNAUTHORIZED, assertThrows(BusinessException.class,
                () -> service.refresh("   ")).getErrorCode());
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    @DisplayName("拿访问令牌来刷新：401，提示要用刷新令牌")
    void refreshRejectsAccessToken() {
        when(tokenIssuer.parse("access")).thenReturn(parsed(false, 0, "jti-a", 100L));

        BusinessException e = assertThrows(BusinessException.class, () -> service.refresh("access"));

        assertEquals(ErrorCode.UNAUTHORIZED, e.getErrorCode());
        assertTrue(e.getMessage().contains("刷新令牌"));
        verify(tokenRevocation, never()).revoke(any(), anyLong());
    }

    @Test
    @DisplayName("刷新令牌已被拉黑：401，且不再签发")
    void refreshRejectsRevokedToken() {
        when(tokenIssuer.parse("refresh-old")).thenReturn(parsed(true, 0, "jti-old", 3000L));
        when(tokenRevocation.isRevoked("jti-old")).thenReturn(true);

        assertEquals(ErrorCode.UNAUTHORIZED, assertThrows(BusinessException.class,
                () -> service.refresh("refresh-old")).getErrorCode());
        verify(tokenIssuer, never()).issue(any());
    }

    @Test
    @DisplayName("刷新时账号已被删除：401")
    void refreshRejectsMissingUser() {
        when(tokenIssuer.parse("refresh-old")).thenReturn(parsed(true, 0, "jti-old", 3000L));
        when(tokenRevocation.isRevoked("jti-old")).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertEquals(ErrorCode.UNAUTHORIZED, assertThrows(BusinessException.class,
                () -> service.refresh("refresh-old")).getErrorCode());
    }

    @Test
    @DisplayName("刷新时账号被禁用：403")
    void refreshRejectsDisabledUser() {
        User disabled = User.restore(USER_ID, "alice", "alice@example.com", HASH, "Alice",
                UserStatus.DISABLED, 0, null, 0);
        when(tokenIssuer.parse("refresh-old")).thenReturn(parsed(true, 0, "jti-old", 3000L));
        when(tokenRevocation.isRevoked("jti-old")).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(disabled));

        assertEquals(ErrorCode.ACCOUNT_DISABLED, assertThrows(BusinessException.class,
                () -> service.refresh("refresh-old")).getErrorCode());
    }

    @Test
    @DisplayName("令牌版本落后于数据库：401，改角色后旧令牌不能再续命")
    void refreshRejectsStaleTokenVersion() {
        User bumped = User.restore(USER_ID, "alice", "alice@example.com", HASH, "Alice",
                UserStatus.ACTIVE, 0, null, 3);
        when(tokenIssuer.parse("refresh-old")).thenReturn(parsed(true, 2, "jti-old", 3000L));
        when(tokenRevocation.isRevoked("jti-old")).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(bumped));

        BusinessException e = assertThrows(BusinessException.class, () -> service.refresh("refresh-old"));

        assertEquals(ErrorCode.UNAUTHORIZED, e.getErrorCode());
        verify(tokenRevocation, never()).revoke(any(), anyLong());
        verify(tokenIssuer, never()).issue(any());
    }

    /* ---------------- 登出 ---------------- */

    @Test
    @DisplayName("登出：按剩余有效期拉黑当前 jti")
    void logoutRevokesCurrentToken() {
        long expiresAt = Instant.now().getEpochSecond() + 600;

        service.logout(new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of(), "jti-now", expiresAt));

        ArgumentCaptor<Long> ttl = ArgumentCaptor.forClass(Long.class);
        verify(tokenRevocation).revoke(eq("jti-now"), ttl.capture());
        assertTrue(ttl.getValue() <= 600 && ttl.getValue() > 590, "TTL 应为剩余秒数，实际 " + ttl.getValue());
    }

    @Test
    @DisplayName("登出时没有令牌身份：静默返回，不报错也不误拉黑")
    void logoutWithoutIdentityIsNoop() {
        service.logout(null);
        service.logout(new LoginUser(USER_ID, "alice", List.of(), List.of(), null, 0L));

        verifyNoInteractions(tokenRevocation);
    }

    /* ---------------- 当前用户与权限 ---------------- */

    @Test
    @DisplayName("当前用户：回源数据库取最新昵称与权限")
    void currentUserReadsFreshState() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(userRepository.findRoleCodesByUserId(USER_ID)).thenReturn(List.of(Role.USER, Role.REVIEWER));
        when(userRepository.findPermissionCodesByUserId(USER_ID)).thenReturn(List.of("diary:audit"));

        MeVO me = service.currentUser(USER_ID);

        assertEquals("Alice", me.nickname());
        assertEquals(List.of("diary:audit"), me.permissions());
    }

    @Test
    @DisplayName("当前用户不存在：401")
    void currentUserRejectsMissingUser() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.UNAUTHORIZED, assertThrows(BusinessException.class,
                () -> service.currentUser(USER_ID)).getErrorCode());
    }

    @Test
    @DisplayName("权限快照：角色与权限码分组返回")
    void permissionsOfReturnsBothLists() {
        when(userRepository.findRoleCodesByUserId(USER_ID)).thenReturn(List.of(Role.REVIEWER));
        when(userRepository.findPermissionCodesByUserId(USER_ID)).thenReturn(List.of("diary:audit", "report:handle"));

        PermissionsVO vo = service.permissionsOf(USER_ID);

        assertEquals(List.of(Role.REVIEWER), vo.roles());
        assertEquals(2, vo.permissions().size());
    }

    /* ---------------- 表单实时校验 ---------------- */

    @Test
    @DisplayName("用户名可用性：短于 3 位直接判否，不查库")
    void usernameAvailabilityRejectsShortInput() {
        assertFalse(service.isUsernameAvailable("ab"));
        assertFalse(service.isUsernameAvailable(null));
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("用户名可用性：未被占用返回 true")
    void usernameAvailabilityQueriesRepository() {
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        assertTrue(service.isUsernameAvailable(" alice "));

        when(userRepository.existsByUsername("bob")).thenReturn(true);
        assertFalse(service.isUsernameAvailable("bob"));
    }

    @Test
    @DisplayName("邮箱可用性：空值判否，占用返回 false")
    void emailAvailability() {
        assertFalse(service.isEmailAvailable("  "));

        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        assertTrue(service.isEmailAvailable("alice@example.com"));
    }

    /* ---------------- 自助修改密码 ---------------- */

    private static final String NEW_HASH = "$2b$10$zyxwvutsrqponmlkjihgfe";

    private static final long TEN_MINUTES = 600L;

    @Test
    @DisplayName("改密成功：写入新哈希、令牌版本 +1、当前令牌立即拉黑")
    void changePasswordRotatesHashAndToken() {
        long expiresAt = Instant.now().getEpochSecond() + TEN_MINUTES;
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(passwordHasher.matches("User@123", HASH)).thenReturn(true);
        when(passwordHasher.matches("NewPass123", HASH)).thenReturn(false);
        when(passwordHasher.encode("NewPass123")).thenReturn(NEW_HASH);

        service.changePassword(
                new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of(), "jti-pwd", expiresAt),
                "User@123", "NewPass123");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals(NEW_HASH, captor.getValue().getPasswordHash(), "落库的必须是新哈希");
        assertEquals(1, captor.getValue().getTokenVersion(), "改密必须让旧令牌全部失效");
        assertEquals(0, captor.getValue().getFailedLoginCount(), "改密不该顺手清失败计数");

        ArgumentCaptor<Long> ttl = ArgumentCaptor.forClass(Long.class);
        verify(tokenRevocation).revoke(eq("jti-pwd"), ttl.capture());
        assertTrue(ttl.getValue() <= TEN_MINUTES && ttl.getValue() > TEN_MINUTES - 10);
    }

    @Test
    @DisplayName("原密码不对：40005，不编码新密码也不落库")
    void changePasswordRejectsWrongOldPassword() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(passwordHasher.matches("Wrong123", HASH)).thenReturn(false);

        BusinessException e = assertThrows(BusinessException.class, () -> service.changePassword(
                new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of(), "jti-pwd", 0L),
                "Wrong123", "NewPass123"));

        assertEquals(ErrorCode.WRONG_OLD_PASSWORD, e.getErrorCode());
        verify(passwordHasher, never()).encode(any());
        verify(userRepository, never()).save(any());
        verifyNoInteractions(tokenRevocation);
    }

    @Test
    @DisplayName("新旧密码相同：拒绝，界面上的「修改成功」不能是假的")
    void changePasswordRejectsSamePassword() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(passwordHasher.matches("User@123", HASH)).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class, () -> service.changePassword(
                new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of(), "jti-pwd", 0L),
                "User@123", "User@123"));

        assertEquals(ErrorCode.VALIDATION_ERROR, e.getErrorCode());
        verify(passwordHasher, never()).encode(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("新密码为空白：40001，连库都不查")
    void changePasswordRejectsBlankNewPassword() {
        BusinessException e = assertThrows(BusinessException.class, () -> service.changePassword(
                new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of(), "jti-pwd", 0L),
                "User@123", "   "));

        assertEquals(ErrorCode.WEAK_PASSWORD, e.getErrorCode());
        verifyNoInteractions(userRepository);
    }

    @Test
    @DisplayName("账号已被删除：401，不泄露「用户不存在」的细节")
    void changePasswordRejectsMissingUser() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class, () -> service.changePassword(
                new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of(), "jti-pwd", 0L),
                "User@123", "NewPass123"));

        assertEquals(ErrorCode.UNAUTHORIZED, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("令牌没有 jti：只靠 tokenVersion 失效，不误调黑名单")
    void changePasswordWithoutJtiSkipsBlacklist() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(passwordHasher.matches("User@123", HASH)).thenReturn(true);
        when(passwordHasher.matches("NewPass123", HASH)).thenReturn(false);
        when(passwordHasher.encode("NewPass123")).thenReturn(NEW_HASH);

        service.changePassword(
                new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of(), null, 0L),
                "User@123", "NewPass123");

        verify(userRepository).save(any());
        verifyNoInteractions(tokenRevocation);
    }

    /* ---------------- 自助改资料 ---------------- */

    private static LoginUser me() {
        return new LoginUser(USER_ID, "alice", List.of(Role.USER), List.of("diary:create"), "jti-1", 0L);
    }

    @Test
    @DisplayName("改资料：返回最新的用户信息，昵称已更新")
    void updateProfile_returnsFreshUser() {
        // 用一个 holder 模拟"落库之后再查能读到新值"：updateProfile 里 save 完会回源查一次
        User[] stored = {activeUser()};
        when(userRepository.findById(USER_ID)).thenAnswer(invocation -> Optional.of(stored[0]));
        when(userRepository.save(any())).thenAnswer(invocation -> {
            stored[0] = invocation.getArgument(0);
            return stored[0];
        });
        when(userRepository.findRoleCodesByUserId(USER_ID)).thenReturn(List.of(Role.USER));
        when(userRepository.findPermissionCodesByUserId(USER_ID)).thenReturn(List.of("diary:create"));

        MeVO updated = service.updateProfile(me(), "新昵称", "alice@example.com");

        assertEquals("新昵称", updated.nickname());
        assertEquals("alice", updated.username());
        verify(userRepository).save(any());
    }

    @Test
    @DisplayName("改资料：邮箱被他人占用返回 40902，且不落库")
    void updateProfile_rejectsTakenEmail() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.updateProfile(me(), "新昵称", "taken@example.com"));

        assertEquals(ErrorCode.EMAIL_EXISTS, e.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("改资料：邮箱没变时不查重，避免被自己拦住")
    void updateProfile_sameEmailSkipsDuplicateCheck() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(activeUser()));
        when(userRepository.findRoleCodesByUserId(USER_ID)).thenReturn(List.of(Role.USER));
        when(userRepository.findPermissionCodesByUserId(USER_ID)).thenReturn(List.of());

        service.updateProfile(me(), "新昵称", "alice@example.com");

        verify(userRepository, never()).existsByEmail(any());
        verify(userRepository).save(any());
    }

    @Test
    @DisplayName("改资料：账号已被删除时按未授权处理")
    void updateProfile_missingUser() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.updateProfile(me(), "新昵称", null));

        assertEquals(ErrorCode.UNAUTHORIZED, e.getErrorCode());
    }

    /* ---------------- 构造工具 ---------------- */

    private static User activeUser() {
        return User.restore(USER_ID, "alice", "alice@example.com", HASH, "Alice",
                UserStatus.ACTIVE, 0, null, 0);
    }

    private static User withId(User user, Long id) {
        return User.restore(id, user.getUsername(), user.getEmail(), user.getPasswordHash(),
                user.getNickname(), user.getStatus(), user.getFailedLoginCount(),
                user.getLockedUntil(), user.getTokenVersion());
    }

    private static ParsedToken parsed(boolean refreshToken, int tokenVersion, String jti, long remaining) {
        return new ParsedToken(USER_ID, "alice", List.of(Role.USER), List.of(), tokenVersion,
                jti, refreshToken, remaining);
    }
}
