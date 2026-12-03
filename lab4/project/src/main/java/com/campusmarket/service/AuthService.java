package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.LogType;
import com.campusmarket.model.Role;
import com.campusmarket.model.User;
import com.campusmarket.repository.Database;
import com.campusmarket.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 注册、登录与会话管理（REQ-001、REQ-015）。
 */
public class AuthService {

  /** 会话有效期。 */
  public static final Duration SESSION_TTL = Duration.ofHours(2);

  private static final Pattern STUDENT_ID = Pattern.compile("^\\d{9}$");
  private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
  private static final Pattern PASSWORD = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{6,20}$");

  private final Database db;
  private final UserRepository users;
  private final LogService logs;
  private final PasswordHasher hasher;
  private final Clock clock;
  private final Map<String, Session> sessions = new ConcurrentHashMap<>();

  /** 创建认证服务。 */
  public AuthService(Database db, UserRepository users, LogService logs, PasswordHasher hasher,
      Clock clock) {
    this.db = db;
    this.users = users;
    this.logs = logs;
    this.hasher = hasher;
    this.clock = clock;
  }

  /**
   * 普通用户注册。账号必须是 9 位学号或 11 位手机号，且全局唯一。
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
    return db.inTransaction(() -> {
      if (users.findByAccount(acc).isPresent()) {
        throw BusinessException.conflict("账号已存在，请直接登录");
      }
      long id;
      try {
        id = users.insert(acc, nick, hasher.hash(password), contactText, Role.USER,
            LocalDateTime.now(clock));
      } catch (Database.UniqueViolationException e) {
        throw BusinessException.conflict("账号已存在，请直接登录");
      }
      User user = users.findById(id).orElseThrow();
      logs.record(user, LogType.REGISTER, "USER", id, null, null, null, null);
      return user;
    });
  }

  /**
   * 由后台预置管理员账号，不对外开放注册入口。
   *
   * @return 管理员用户
   */
  public User createAdmin(String account, String nickname, String password) {
    return db.inTransaction(() -> {
      long id = users.insert(account, nickname, hasher.hash(password), null, Role.ADMIN,
          LocalDateTime.now(clock));
      return users.findById(id).orElseThrow();
    });
  }

  /**
   * 登录并发放会话凭证。
   *
   * @return 会话
   */
  public Session login(String account, String password) {
    String acc = Guards.requireText(account, "请填写账号");
    Guards.requireText(password, "请填写密码");
    User user = users.findByAccount(acc).orElse(null);
    if (user == null || !hasher.matches(password, user.passwordHash())) {
      throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号或密码错误");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    // 过期会话只有在被再次使用时才会删除，登录时顺便清理，避免越积越多
    sessions.values().removeIf(s -> !now.isBefore(s.expiresAt()));
    Session session = new Session(UUID.randomUUID().toString(), user, now.plus(SESSION_TTL));
    sessions.put(session.token(), session);
    return session;
  }

  /**
   * 校验会话凭证并返回最新的用户信息。凭证不存在、伪造或过期都视为未登录。
   *
   * @return 当前用户
   */
  public User authenticate(String token) {
    Session session = token == null ? null : sessions.get(token);
    if (session == null) {
      throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    if (!now.isBefore(session.expiresAt())) {
      sessions.remove(token);
      throw new BusinessException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
    }
    User user = users.findById(session.user().id()).orElseThrow(
        () -> new BusinessException(ErrorCode.UNAUTHORIZED, "账号不存在，请重新登录"));
    sessions.put(token, new Session(token, user, now.plus(SESSION_TTL)));
    return user;
  }

  /** 当前保存的会话数，供测试检查过期会话是否被清理。 */
  int sessionCount() {
    return sessions.size();
  }

  /** 退出登录。 */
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
}
