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
import com.daytrace.domain.repository.RoleRepository;
import com.daytrace.domain.repository.UserRepository;
import com.daytrace.domain.service.PasswordHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 认证相关的应用服务。
 *
 * <p>应用层的定位：编排用例，不写业务规则。规则在 {@link User} 里，持久化在仓储里，
 * 令牌签发与作废通过端口交给基础设施层。这一层只负责「顺序、事务边界、异常语义」。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthApplicationService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordHasher passwordHasher;
    private final TokenIssuer tokenIssuer;
    private final TokenRevocation tokenRevocation;
    private final LoginAttemptRecorder loginAttemptRecorder;

    /**
     * 注册新用户。
     *
     * <p>先查重是为了给出友好提示（409 + 明确说哪个字段冲突）；真正的并发安全由
     * {@code uk_user_username} 唯一索引保证，仓储层会把 {@code DuplicateKeyException} 翻译成同样的 409。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserVO register(RegisterCommand command) {
        String username = trim(command.username());
        String email = trim(command.email());

        // 防御性检查：接口层有 @NotBlank，但应用服务可能被其他入口（后台导入、初始化脚本）调用，
        // 不能让 null 一路走到 User.register 才靠正则短路。
        if (username == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户名不能为空");
        }

        if (userRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        // 明文密码只在此处短暂存在：编码后立刻丢弃，不进任何日志。
        String passwordHash = passwordHasher.encode(command.password());
        User user = User.register(username, email, passwordHash, command.nickname());
        User saved = userRepository.save(user);

        Role defaultRole = roleRepository.findByCode(Role.USER)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_ERROR,
                        "系统缺少默认角色 USER，请先执行 data.sql 初始化"));
        userRepository.assignRoles(saved.getId(), List.of(defaultRole.id()));

        log.info("用户注册成功：id={}, username={}", saved.getId(), saved.getUsername());
        return UserVO.of(saved, List.of(defaultRole.code()));
    }

    /**
     * 登录。
     *
     * <p>安全上的三个刻意选择：
     * <ol>
     *   <li><b>用户不存在与密码错误返回同一个错误</b>（{@code BAD_CREDENTIALS}）。
     *       区分开来等于给攻击者一个用户名枚举接口："此用户不存在"能用来筛出有效账号。</li>
     *   <li><b>先判断锁定再验密码</b>。若先验密码，锁定期内的攻击者仍能通过响应时间
     *       推断密码是否正确（命中时耗时更长，因为要 BCrypt 比对）。</li>
     *   <li><b>失败计数真实落库</b>，不做内存计数。否则重启一次服务，暴力破解进度就被清零。</li>
     * </ol>
     */
    @Transactional(rollbackFor = Exception.class)
    public LoginResult login(LoginCommand command) {
        String username = trim(command.username());
        String rawPassword = command.password();
        if (username == null || rawPassword == null) {
            throw new BusinessException(ErrorCode.BAD_CREDENTIALS);
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_CREDENTIALS));

        if (user.isDisabled()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (user.isLocked()) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
        }

        if (!passwordHasher.matches(rawPassword, user.getPasswordHash())) {
            // 用独立事务记录失败次数：本方法随后会抛异常并回滚，
            // 若保存动作在同一个事务里，失败计数会被一起撤销，"5 次锁定"永远不生效。
            loginAttemptRecorder.recordFailure(user);
            throw new BusinessException(ErrorCode.BAD_CREDENTIALS);
        }

        User success = user.onLoginSuccess();
        userRepository.save(success);
        userRepository.updateLastLoginAt(success.getId(), LocalDateTime.now());

        log.info("登录成功：id={}, username={}", success.getId(), success.getUsername());
        return buildLoginResult(success);
    }

    /**
     * 用刷新令牌换一对新令牌。
     *
     * <p>刷新令牌**一次性使用**：换完立刻把旧的 jti 拉黑。否则一个被窃取的刷新令牌
     * 可以在 7 天里反复续命，而受害者毫无察觉。轮换之后，攻击者一旦刷新，受害者下次刷新
     * 就会失败并被迫重新登录——这本身就是一次入侵信号。
     */
    @Transactional(rollbackFor = Exception.class)
    public TokenPair refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "缺少刷新令牌");
        }

        ParsedToken parsed = tokenIssuer.parse(refreshToken);
        if (!parsed.refreshToken()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请使用刷新令牌换取访问令牌");
        }
        if (tokenRevocation.isRevoked(parsed.jti())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "刷新令牌已失效，请重新登录");
        }

        User user = userRepository.findById(parsed.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在"));
        if (user.isDisabled()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }
        // 刷新频率低，这里直接查库校验版本，不吃 5 分钟缓存的延迟
        if (user.getTokenVersion() != parsed.tokenVersion()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录状态已失效，请重新登录");
        }

        tokenRevocation.revoke(parsed.jti(), parsed.remainingSeconds());

        List<String> roles = userRepository.findRoleCodesByUserId(user.getId());
        List<String> permissions = userRepository.findPermissionCodesByUserId(user.getId());
        log.info("刷新令牌成功：userId={}", user.getId());
        return tokenIssuer.issue(new TokenPayload(
                user.getId(), user.getUsername(), roles, permissions, user.getTokenVersion()));
    }

    /**
     * 登出：把当前令牌的 jti 立刻作废。
     *
     * <p>这一步是"退出登录"能不能算数的关键。只在前端删 token 的话，
     * 旧 token 在过期前依然能调通接口——这也正是很多"看起来做了登出、实际没做"的项目
     * 在验收时被打回的原因。
     */
    public void logout(LoginUser loginUser) {
        if (loginUser == null || loginUser.jti() == null) {
            return;
        }
        long ttlSeconds = loginUser.expiresAtEpochSecond() - Instant.now().getEpochSecond();
        tokenRevocation.revoke(loginUser.jti(), ttlSeconds);
        log.info("用户登出：id={}, username={}", loginUser.id(), loginUser.username());
    }

    /**
     * 自助修改密码。
     *
     * <p>顺序上的两个细节：
     * <ol>
     *   <li><b>先验原密码再编码新密码。</b> BCrypt 一次比对约 100ms，先 encode 再发现原密码错了，
     *       等于白算一次；更重要的是，这样"原密码错误"的响应快于"原密码正确"，
     *       攻击者无法通过时间差探测。</li>
     *   <li><b>新旧密码相同时直接拒绝。</b> 界面上的"修改成功"如果其实什么都没变，
     *       用户会以为旧密码已经泄露并被轮换过了。</li>
     * </ol>
     *
     * <p>改完后<b>当前令牌立即作废</b>（拉黑 jti + 领域层递增 tokenVersion）：
     * 用户必须用新密码重新登录，这样"密码已改"这件事才对所有会话同时生效。
     */
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(LoginUser loginUser, String oldPassword, String newPassword) {
        if (loginUser == null || loginUser.id() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (newPassword == null || newPassword.isBlank()) {
            throw new BusinessException(ErrorCode.WEAK_PASSWORD, "新密码不能为空");
        }

        User user = userRepository.findById(loginUser.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在"));

        if (!passwordHasher.matches(oldPassword, user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.WRONG_OLD_PASSWORD);
        }
        if (passwordHasher.matches(newPassword, user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "新密码不能与原密码相同");
        }

        String encoded = passwordHasher.encode(newPassword);
        userRepository.save(user.changePassword(encoded));

        // 双保险：领域层已经把 tokenVersion +1（过滤令牌时会比对），
        // 这里再把当前这张的 jti 登记进黑名单，避免版本校验被绕过时的窗口期。
        if (loginUser.jti() != null) {
            long ttlSeconds = loginUser.expiresAtEpochSecond() - Instant.now().getEpochSecond();
            tokenRevocation.revoke(loginUser.jti(), ttlSeconds);
        }

        log.info("用户修改密码：id={}, username={}", user.getId(), user.getUsername());
    }

    /**
     * 自助修改资料（昵称、邮箱）。
     *
     * <p>与"管理员改用户资料"共用同一段领域逻辑（{@link User#updateProfile}），
     * 区别只在这里的身份是本人，不需要额外鉴权 —— 能改的只有自己那一行。
     *
     * <p>邮箱查重要排除"本来就是这个邮箱"，否则"只改昵称"会被自己拦住。
     * 改完返回最新的 {@link MeVO}，前端可以直接替换本地用户信息，不必再调一次 {@code /me}。
     */
    @Transactional(rollbackFor = Exception.class)
    public MeVO updateProfile(LoginUser loginUser, String nickname, String email) {
        User user = userRepository.findById(loginUser.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在"));
        boolean emailChanged = email != null && !email.isBlank()
                && !email.equalsIgnoreCase(user.getEmail() == null ? "" : user.getEmail());
        if (emailChanged && userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_EXISTS);
        }

        userRepository.save(user.updateProfile(nickname, email));
        log.info("用户自助修改资料：id={}, username={}", user.getId(), user.getUsername());
        return currentUser(user.getId());
    }

    /**
     * 当前登录用户（回源数据库取最新昵称与权限）。
     *
     * <p>不直接用令牌里的声明：用户可能刚被改了昵称或被收回权限，令牌里的快照已经过时。
     * 这个接口本来就是前端刷新页面时调用，频率低，查库可以接受。
     */
    @Transactional(readOnly = true)
    public MeVO currentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在"));
        return MeVO.of(user,
                userRepository.findRoleCodesByUserId(userId),
                userRepository.findPermissionCodesByUserId(userId));
    }

    /**
     * 当前用户的角色与权限码。
     *
     * <p>同样回源数据库，理由和 {@link #currentUser(Long)} 一致：管理员刚调整过角色时，
     * 令牌里还是签发那一刻的旧权限级别，前端若照旧快照渲染，就会出现"按钮能点、点下去 403"。
     */
    @Transactional(readOnly = true)
    public PermissionsVO permissionsOf(Long userId) {
        return new PermissionsVO(
                userRepository.findRoleCodesByUserId(userId),
                userRepository.findPermissionCodesByUserId(userId));
    }

    /**
     * 用户名是否可用，供注册表单做实时提示。
     *
     * <p>只返回布尔值，不泄露"存在但已注销"这类信息。
     */
    @Transactional(readOnly = true)
    public boolean isUsernameAvailable(String username) {
        String value = trim(username);
        if (value == null || value.length() < 3) {
            return false;
        }
        return !userRepository.existsByUsername(value);
    }

    /**
     * 邮箱是否可用。
     */
    @Transactional(readOnly = true)
    public boolean isEmailAvailable(String email) {
        String value = trim(email);
        if (value == null) {
            return false;
        }
        return !userRepository.existsByEmail(value);
    }

    private LoginResult buildLoginResult(User user) {
        List<String> roles = userRepository.findRoleCodesByUserId(user.getId());
        List<String> permissions = userRepository.findPermissionCodesByUserId(user.getId());
        TokenPair token = tokenIssuer.issue(new TokenPayload(
                user.getId(), user.getUsername(), roles, permissions, user.getTokenVersion()));
        return new LoginResult(token, MeVO.of(user, roles, permissions));
    }

    private static String trim(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
