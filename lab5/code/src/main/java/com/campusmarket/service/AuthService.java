package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.AccountStatus;
import com.campusmarket.model.LogType;
import com.campusmarket.model.Role;
import com.campusmarket.model.User;
import com.campusmarket.repository.Database;
import com.campusmarket.repository.MetaRepository;
import com.campusmarket.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 注册、登录与会话管理（REQ-001、REQ-015），以及实验五新增的初始化与账号权限管理。
 *
 * <p>桌面界面和 HTTP 接口共用这里的业务操作，两边各自校验自己的输入格式：
 * 桌面端账号是学号或手机号，HTTP 接口按课程公共约定使用小写用户名。
 */
public class AuthService {

  /** 会话有效期。 */
  public static final Duration SESSION_TTL = Duration.ofHours(2);

  /** 通过 HTTP 接口初始化时创建的业务管理员的显示名。 */
  public static final String INITIAL_ADMIN_NAME = "课程业务管理员";

  /** 登录失败时的统一错误原因：账号不存在、密码错误或账号已停用。 */
  public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";

  private static final String META_INITIAL_ADMIN = "initial_admin_id";
  private static final String TARGET = "USER";

  private static final Pattern STUDENT_ID = Pattern.compile("^\\d{9}$");
  private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
  private static final Pattern PASSWORD = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{6,20}$");

  private static final SecureRandom RANDOM = new SecureRandom();

  private final Database db;
  private final UserRepository users;
  private final MetaRepository meta;
  private final LogService logs;
  private final PasswordHasher hasher;
  private final Clock clock;
  private final Map<String, Session> sessions = new ConcurrentHashMap<>();
  private volatile String dummyHash;

  /** 创建认证服务。 */
  public AuthService(Database db, UserRepository users, LogService logs, PasswordHasher hasher,
      Clock clock) {
    this.db = db;
    this.users = users;
    this.meta = new MetaRepository(db);
    this.logs = logs;
    this.hasher = hasher;
    this.clock = clock;
  }

  /**
   * 普通用户注册（桌面端）。账号必须是 9 位学号或 11 位手机号，且全局唯一。
   *
   * @return 新注册的用户
   */
  public User register(String account, String nickname, String password, String contact) {
    String acc = Guards.requireText(account, "请填写学号或手机号");
    if (!STUDENT_ID.matcher(acc).matches() && !PHONE.matcher(acc).matches()) {
      throw BusinessException.validation("账号必须是 9 位学号或 11 位手机号");
    }
    String nick = Guards.limit(Guards.requireText(nickname, "请填写昵称"), 20, "昵称");
    if (password == null || !PASSWORD.matcher(password).matches()) {
      throw BusinessException.validation("密码需为 6~20 位，且同时包含字母和数字");
    }
    String contactText = Guards.limit(Guards.requireText(contact,
        "请填写联系方式（微信或手机号），卖家确认预约后才会展示给交易对方"), 50, "联系方式");
    return createUser(acc, nick, password, contactText, Role.USER, LogType.REGISTER);
  }

  /**
   * 注册账号（HTTP 接口）。用户名、密码和显示名的格式已由调用方按公共约定校验，
   * 这里只检查服务是否已经初始化以及用户名是否被占用。新账号的角色总是普通用户。
   *
   * @param displayName 显示名，为 null 时使用用户名
   * @return 新注册的用户
   */
  public User registerAccount(String username, String password, String displayName) {
    if (!isInitialized()) {
      throw new BusinessException(ErrorCode.CONFLICT, "NOT_INITIALIZED",
          "服务尚未初始化，请先创建初始管理员");
    }
    return createUser(username, displayName == null ? username : displayName, password, null,
        Role.USER, LogType.REGISTER);
  }

  /**
   * 由后台预置管理员账号，不对外开放注册入口（桌面端演示数据使用）。
   *
   * @return 管理员用户
   */
  public User createAdmin(String account, String nickname, String password) {
    return createUser(account, nickname, password, null, Role.ADMIN, null);
  }

  /**
   * 用初始化令牌创建第一个业务管理员（HTTP 接口 POST /v1/bootstrap）。
   * 管理员账号和初始化标记在同一个事务里写入，已经初始化或已有任何账号时拒绝。
   *
   * @return 初始管理员
   */
  public User bootstrap(String username, String password) {
    if (isInitialized()) {
      throw alreadyInitialized();
    }
    String hash = hasher.hash(password);
    return db.inTransaction(() -> {
      if (isInitialized() || users.count() > 0) {
        throw alreadyInitialized();
      }
      long id = users.insert(username, INITIAL_ADMIN_NAME, hash, null, Role.ADMIN, now());
      meta.insert(META_INITIAL_ADMIN, Long.toString(id));
      User admin = users.findById(id).orElseThrow();
      logs.record(admin, LogType.INIT_ADMIN, TARGET, id, null, null, Role.ADMIN.label(), null);
      return admin;
    });
  }

  /** 是否已经通过 bootstrap 创建了初始管理员。 */
  public boolean isInitialized() {
    return initialAdminId().isPresent();
  }

  /** 初始管理员的编号，尚未初始化时为空。 */
  public Optional<Long> initialAdminId() {
    return meta.get(META_INITIAL_ADMIN).map(Long::valueOf);
  }

  /**
   * 预先计算一次哈希。JVM 刚启动时 BCrypt 还没有被即时编译，第一次登录会明显偏慢，
   * 服务端在开始监听端口之前调用它。
   */
  public void warmUp() {
    hasher.matches("warm-up-password", dummyHash());
  }

  /**
   * 登录并发放会话凭证（桌面端）。
   *
   * @return 会话
   */
  public Session login(String account, String password) {
    String acc = Guards.requireText(account, "请填写账号");
    Guards.requireText(password, "请填写密码");
    return openSession(acc, password);
  }

  /**
   * 校验账号密码并签发新的会话，不再检查输入格式（由各入口自行校验）。
   * 账号不存在、密码错误或账号已停用都返回同一个错误，避免泄露账号是否存在。
   *
   * @return 新会话，每次登录的凭证都不同
   */
  public Session openSession(String account, String password) {
    User user = users.findByAccount(account).orElse(null);
    if (user == null) {
      // 账号不存在时也做一次同样耗时的比对，响应时间不暴露账号是否存在
      hasher.matches(password, dummyHash());
      throw invalidCredentials();
    }
    if (!hasher.matches(password, user.passwordHash()) || !user.isActive()) {
      throw invalidCredentials();
    }
    // 比对密码期间账号可能被停用或改了权限，在数据库锁内复核后再签发，与 updateAccess 互斥
    return db.inTransaction(() -> {
      User current = users.findById(user.id()).orElse(null);
      if (current == null || !current.isActive()
          || !current.passwordHash().equals(user.passwordHash())) {
        throw invalidCredentials();
      }
      LocalDateTime now = now();
      // 过期会话只有在被再次使用时才会删除，登录时顺便清理，避免越积越多
      sessions.values().removeIf(s -> !now.isBefore(s.expiresAt()));
      Session session = new Session(newToken(), current, now.plus(SESSION_TTL));
      sessions.put(session.token(), session);
      return session;
    });
  }

  /**
   * 校验会话凭证并返回最新的用户信息。凭证不存在、伪造、过期、已撤销或账号已停用都视为未登录。
   *
   * @return 当前用户
   */
  public User authenticate(String token) {
    Session session = token == null ? null : sessions.get(token);
    if (session == null) {
      throw unauthenticated("登录已失效，请重新登录");
    }
    // 在数据库锁内完成校验和续期，与 updateAccess 撤销令牌互斥
    return db.inTransaction(() -> {
      LocalDateTime now = now();
      if (!now.isBefore(session.expiresAt())) {
        sessions.remove(token, session);
        throw unauthenticated("登录已过期，请重新登录");
      }
      User user = users.findById(session.user().id()).orElse(null);
      if (user == null || !user.isActive()) {
        sessions.remove(token, session);
        throw unauthenticated("账号不存在或已停用，请重新登录");
      }
      if (!sessions.replace(token, session, new Session(token, user, now.plus(SESSION_TTL)))) {
        throw unauthenticated("登录已失效，请重新登录");
      }
      return user;
    });
  }

  /** 当前保存的会话数，供测试检查过期会话是否被清理。 */
  int sessionCount() {
    return sessions.size();
  }

  /** 退出登录，只撤销这一个凭证，同一账号的其他会话不受影响。 */
  public void logout(String token) {
    if (token != null) {
      sessions.remove(token);
    }
  }

  /**
   * 修改本人联系方式。
   *
   * @return 修改后的用户
   */
  public User updateContact(User actor, String contact) {
    Guards.requireLogin(actor);
    String value = Guards.limit(Guards.requireText(contact, "联系方式不能为空"), 50, "联系方式");
    users.updateContact(actor.id(), value);
    return users.findById(actor.id()).orElseThrow();
  }

  /**
   * 列出全部账号，含停用账号，仅管理员可用。
   *
   * @return 按编号升序的账号列表
   */
  public List<User> listAccounts(User admin) {
    Guards.requireAdmin(admin);
    return users.findAll();
  }

  /**
   * 检查管理员能否调整目标账号：不能修改本人，也不能修改初始管理员。
   *
   * @throws BusinessException 无权修改时
   */
  public void requireManageable(User admin, long targetId) {
    Guards.requireAdmin(admin);
    if (targetId == admin.id() || initialAdminId().map(id -> id == targetId).orElse(false)) {
      throw BusinessException.forbidden("不能修改本人或初始业务管理员的角色和状态");
    }
  }

  /**
   * 管理员一次提交目标账号的角色和状态。任何实际变化都会撤销目标账号的全部会话，
   * 提交值与现有值相同时不做修改，已有会话继续有效。
   *
   * @return 更新后的账号
   */
  public User updateAccess(User admin, long targetId, Role role, AccountStatus status) {
    requireManageable(admin, targetId);
    return db.inTransaction(() -> {
      User target = users.findById(targetId)
          .orElseThrow(() -> BusinessException.notFound("账号不存在"));
      if (target.role() == role && target.status() == status) {
        return target;
      }
      users.updateAccess(targetId, role, status);
      sessions.values().removeIf(s -> s.user().id() == targetId);
      logs.record(admin, LogType.CHANGE_ACCESS, TARGET, targetId, null, describe(target),
          role.label() + "、" + status.label(), null);
      return users.findById(targetId).orElseThrow();
    });
  }

  private User createUser(String account, String nickname, String password, String contact,
      Role role, LogType logType) {
    if (users.findByAccount(account).isPresent()) {
      throw usernameTaken();
    }
    // BCrypt 比较耗时，放在事务外计算，避免长时间占用数据库锁
    String hash = hasher.hash(password);
    return db.inTransaction(() -> {
      if (users.findByAccount(account).isPresent()) {
        throw usernameTaken();
      }
      long id;
      try {
        id = users.insert(account, nickname, hash, contact, role, now());
      } catch (Database.UniqueViolationException e) {
        throw usernameTaken();
      }
      User user = users.findById(id).orElseThrow();
      if (logType != null) {
        logs.record(user, logType, TARGET, id, null, null, null, null);
      }
      return user;
    });
  }

  private String dummyHash() {
    String hash = dummyHash;
    if (hash == null) {
      hash = hasher.hash(newToken());
      dummyHash = hash;
    }
    return hash;
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }

  private static String describe(User user) {
    return user.role().label() + "、" + user.status().label();
  }

  private static String newToken() {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static BusinessException usernameTaken() {
    return new BusinessException(ErrorCode.CONFLICT, "USERNAME_TAKEN", "账号已存在，请直接登录");
  }

  private static BusinessException alreadyInitialized() {
    return new BusinessException(ErrorCode.CONFLICT, "ALREADY_INITIALIZED",
        "服务已经初始化，不能重复创建初始管理员");
  }

  private static BusinessException invalidCredentials() {
    return new BusinessException(ErrorCode.UNAUTHORIZED, INVALID_CREDENTIALS, "账号或密码错误");
  }

  private static BusinessException unauthenticated(String message) {
    return new BusinessException(ErrorCode.UNAUTHORIZED, message);
  }
}
