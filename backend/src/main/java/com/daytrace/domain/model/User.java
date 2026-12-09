package com.daytrace.domain.model;

import com.daytrace.domain.exception.BusinessException;
import com.daytrace.domain.exception.ErrorCode;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

/**
 * 用户聚合根。
 *
 * <p>只承载「账号自身是否可用」的规则：锁定、禁用、令牌版本。角色与权限不属于聚合内部状态，
 * 由仓储按需查询，避免一次查询把整张权限图拉进内存。
 *
 * <p>密码在这里只出现哈希值，明文由应用层编码后传入，领域模型不认识 {@code PasswordEncoder}。
 */
@Getter
public class User {

    /** 用户名：3-20 位，字母开头，允许字母数字下划线。 */
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{2,19}$");

    /** 邮箱：够用的宽松校验，真正的有效性靠验证邮件，不在这里做 RFC 5322 全量匹配。 */
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /** 与 {@code sys_user.nickname} 列宽一致。 */
    private static final int MAX_NICKNAME_LENGTH = 50;

    private final Long id;
    private final String username;
    private final String email;
    private final String passwordHash;
    private final String nickname;
    private final UserStatus status;
    private final int failedLoginCount;
    private final LocalDateTime lockedUntil;
    private final int tokenVersion;

    private User(Long id, String username, String email, String passwordHash, String nickname,
                 UserStatus status, int failedLoginCount, LocalDateTime lockedUntil, int tokenVersion) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.status = status;
        this.failedLoginCount = failedLoginCount;
        this.lockedUntil = lockedUntil;
        this.tokenVersion = tokenVersion;
    }

    /**
     * 重建已有用户（仓储从数据库读取时使用）。
     */
    public static User restore(Long id, String username, String email, String passwordHash, String nickname,
                               UserStatus status, int failedLoginCount, LocalDateTime lockedUntil,
                               int tokenVersion) {
        return new User(id, username, email, passwordHash, nickname,
                status == null ? UserStatus.ACTIVE : status,
                failedLoginCount, lockedUntil, tokenVersion);
    }

    /**
     * 注册新用户。这里的校验是最后一道防线：即使有人在别处绕过了 DTO 注解，非法数据也进不了领域。
     *
     * @param passwordHash 已经过 BCrypt 编码的密码，禁止传明文
     */
    public static User register(String username, String email, String passwordHash, String nickname) {
        if (username == null || !USERNAME_PATTERN.matcher(username).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户名需为 3-20 位字母开头的字母、数字或下划线");
        }
        if (email != null && !email.isBlank() && !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "邮箱格式不正确");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new BusinessException(ErrorCode.WEAK_PASSWORD, "密码不能为空");
        }
        String displayName = (nickname == null || nickname.isBlank()) ? username : nickname.trim();
        return new User(null, username, blankToNull(email), passwordHash, displayName,
                UserStatus.ACTIVE, 0, null, 0);
    }

    /**
     * 账号当前是否可登录。
     *
     * <p>锁定期已过的账号视为可用：锁定只按时间生效，不依赖定时任务去改库，
     * 否则任务漏跑一次，用户就被永久锁死了。
     */
    public boolean isLoginable() {
        if (status == UserStatus.DISABLED) {
            return false;
        }
        return lockedUntil == null || lockedUntil.isBefore(LocalDateTime.now());
    }

    public boolean isDisabled() {
        return status == UserStatus.DISABLED;
    }

    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(LocalDateTime.now());
    }

    /** 登录成功：失败计数归零，锁定清除。 */
    public User onLoginSuccess() {
        return new User(id, username, email, passwordHash, nickname, status, 0, null, tokenVersion);
    }

    /**
     * 登录失败：计数 +1，达到阈值则锁定一段时间。
     *
     * <p>返回新实例而不是原地修改，配合同步后的仓储写入，可以避免"半个对象被改了"的中间态。
     */
    public User onLoginFailure(int maxAttempts, int lockMinutes) {
        int nextCount = failedLoginCount + 1;
        LocalDateTime nextLockedUntil = lockedUntil;
        if (maxAttempts > 0 && nextCount >= maxAttempts) {
            nextLockedUntil = LocalDateTime.now().plusMinutes(lockMinutes);
            nextCount = 0;
        }
        return new User(id, username, email, passwordHash, nickname, status, nextCount, nextLockedUntil, tokenVersion);
    }

    /** 改密 / 禁用 / 角色变更时递增，使已签发 Token 全部失效（配合 Redis 黑名单双保险）。 */
    public User bumpTokenVersion() {
        return new User(id, username, email, passwordHash, nickname, status,
                failedLoginCount, lockedUntil, tokenVersion + 1);
    }

    /**
     * 修改密码。
     *
     * <p>两个约束在这里而不是在应用层表达：
     * <ul>
     *   <li><b>只换哈希、不碰其它字段</b>——改密不该顺手清掉失败计数或锁定状态，
     *       "登录失败 4 次后改密码"和"密码改成功了所以失败次数归零"是两件事；</li>
     *   <li><b>必须递增令牌版本</b>——改密的语义就是"我之前的所有会话都不再可信"。
     *       只改哈希的话，攻击者手里那张还没过期的令牌照样能用到过期为止。</li>
     * </ul>
     *
     * @param newPasswordHash 已经过 BCrypt 编码的新密码，禁止传明文
     */
    public User changePassword(String newPasswordHash) {
        if (newPasswordHash == null || newPasswordHash.isBlank()) {
            throw new BusinessException(ErrorCode.WEAK_PASSWORD, "新密码不能为空");
        }
        return new User(id, username, email, newPasswordHash, nickname, status,
                failedLoginCount, lockedUntil, tokenVersion + 1);
    }

    /**
     * 修改个人资料（昵称、邮箱）。
     *
     * <p>用户名不在这里改：它是登录凭据，也是审计日志里的人类可读标识。
     * 允许改的话，"历史日志里的 alice"和"现在的 alice"就对不上了，
     * 事后追查时得先去翻改名记录才知道是同一个人。
     *
     * <p>邮箱可以清空（传 null 或空白）：注册时随手填了一个、之后不想留联系方式的诉求是正当的。
     * 但既然要填，就必须格式正确。
     *
     * <p>不递增令牌版本：昵称和邮箱不进令牌，改了不影响任何人已签发的凭据。
     */
    public User updateProfile(String nickname, String email) {
        if (email != null && !email.isBlank() && !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "邮箱格式不正确");
        }
        String displayName = (nickname == null || nickname.isBlank()) ? username : nickname.trim();
        if (displayName.length() > MAX_NICKNAME_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "昵称不能超过 " + MAX_NICKNAME_LENGTH + " 个字符");
        }
        return new User(id, username, blankToNull(email), passwordHash, displayName,
                status, failedLoginCount, lockedUntil, tokenVersion);
    }

    /**
     * 管理员禁用账号。
     *
     * <p>同时递增令牌版本——这是"禁用立即生效"的唯一手段。只把 {@code status} 改成 0 的话，
     * 对方手里那张还没过期的令牌照样能调接口，因为过滤器根本不查账号状态。
     */
    public User disable() {
        return new User(id, username, email, passwordHash, nickname, UserStatus.DISABLED,
                failedLoginCount, lockedUntil, tokenVersion + 1);
    }

    /** 恢复账号。不递增版本：禁用时已经递增过一次，旧令牌全部作废了。 */
    public User enable() {
        return new User(id, username, email, passwordHash, nickname, UserStatus.ACTIVE,
                failedLoginCount, lockedUntil, tokenVersion);
    }

    /** 管理员手动解锁：清零失败计数并清除锁定时间，让用户不必干等锁定到期。 */
    public User unlock() {
        return new User(id, username, email, passwordHash, nickname, status, 0, null, tokenVersion);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
