package com.campusmarket.repository;

import com.campusmarket.model.AccountStatus;
import com.campusmarket.model.Role;
import com.campusmarket.model.User;
import com.campusmarket.util.Times;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 用户表的读写。
 */
public class UserRepository {

  private static final String COLUMNS =
      "id, account, nickname, password_hash, contact, role, status, created_at";

  private final Database db;

  /** 创建用户仓库。 */
  public UserRepository(Database db) {
    this.db = db;
  }

  /**
   * 新增用户，新账号总是启用状态。
   *
   * @return 新用户编号
   * @throws Database.UniqueViolationException 账号已存在时
   */
  public long insert(String account, String nickname, String passwordHash, String contact,
      Role role, LocalDateTime now) {
    return db.insert("INSERT INTO users (account, nickname, password_hash, contact, role,"
        + " status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
        account, nickname, passwordHash, contact, role.name(), AccountStatus.ACTIVE.name(),
        Times.format(now));
  }

  /** 按编号查找。 */
  public Optional<User> findById(long id) {
    return db.queryOne("SELECT " + COLUMNS + " FROM users WHERE id = ?", UserRepository::map, id);
  }

  /** 按账号查找。 */
  public Optional<User> findByAccount(String account) {
    return db.queryOne("SELECT " + COLUMNS + " FROM users WHERE account = ?",
        UserRepository::map, account);
  }

  /** 全部用户（含停用账号），按编号升序。 */
  public List<User> findAll() {
    return db.query("SELECT " + COLUMNS + " FROM users ORDER BY id", UserRepository::map);
  }

  /** 用户总数。 */
  public long count() {
    return db.queryLong("SELECT COUNT(*) FROM users");
  }

  /** 更新联系方式。 */
  public void updateContact(long id, String contact) {
    db.update("UPDATE users SET contact = ? WHERE id = ?", contact, id);
  }

  /** 同时更新角色与状态。 */
  public void updateAccess(long id, Role role, AccountStatus status) {
    db.update("UPDATE users SET role = ?, status = ? WHERE id = ?", role.name(), status.name(),
        id);
  }

  static User map(ResultSet rs) throws SQLException {
    return new User(rs.getLong("id"), rs.getString("account"), rs.getString("nickname"),
        rs.getString("password_hash"), rs.getString("contact"),
        Role.valueOf(rs.getString("role")), AccountStatus.valueOf(rs.getString("status")),
        Times.parse(rs.getString("created_at")));
  }
}
