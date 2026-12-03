package com.campusmarket.repository;

import com.campusmarket.util.Times;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 请求幂等记录：保存 Request-Id 与第一次执行结果的对应关系。
 */
public class RequestRepository {

  private final Database db;

  /** 创建幂等记录仓库。 */
  public RequestRepository(Database db) {
    this.db = db;
  }

  /**
   * 查找同一用户、同一动作下该请求编号第一次执行的结果。
   *
   * @return 第一次执行得到的对象编号
   */
  public Optional<Long> findResult(String requestId, long userId, String action) {
    return db.queryOne("SELECT result_id FROM request_records WHERE request_id = ?"
        + " AND user_id = ? AND action = ?", rs -> rs.getLong(1), requestId, userId, action);
  }

  /** 记录请求结果。 */
  public void save(String requestId, long userId, String action, long resultId,
      LocalDateTime now) {
    db.update("INSERT INTO request_records (request_id, user_id, action, result_id, created_at)"
        + " VALUES (?, ?, ?, ?, ?)", requestId, userId, action, resultId, Times.format(now));
  }
}
