package com.campusmarket.repository;

import com.campusmarket.model.LogQuery;
import com.campusmarket.model.LogType;
import com.campusmarket.model.OperationLog;
import com.campusmarket.util.Times;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 操作日志表的读写。只提供新增和查询，不提供任何修改或删除方法。
 */
public class LogRepository {

  private final Database db;

  /** 创建日志仓库。 */
  public LogRepository(Database db) {
    this.db = db;
  }

  /**
   * 追加一条日志。
   *
   * @return 新日志编号
   */
  public long insert(OperationLog log) {
    return db.insert("INSERT INTO operation_logs (operator_id, operator_name, type, target_type,"
        + " target_id, item_id, from_status, to_status, reason, time)"
        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        log.operatorId(), log.operatorName(), log.type().name(), log.targetType(),
        log.targetId(), log.itemId(), log.fromStatus(), log.toStatus(), log.reason(),
        Times.format(log.time()));
  }

  /**
   * 多条件组合查询，结果按时间倒序。
   *
   * @param query 查询条件
   * @param limit 最多返回条数
   * @return 日志列表
   */
  public List<OperationLog> query(LogQuery query, int limit) {
    StringBuilder sql = new StringBuilder("SELECT * FROM operation_logs WHERE 1 = 1");
    List<Object> params = new ArrayList<>();
    if (query.from() != null) {
      sql.append(" AND time >= ?");
      params.add(Times.format(query.from().atStartOfDay()));
    }
    if (query.to() != null) {
      sql.append(" AND time < ?");
      params.add(Times.format(query.to().plusDays(1).atStartOfDay()));
    }
    if (query.operator() != null && !query.operator().isBlank()) {
      sql.append(" AND operator_name LIKE ? ESCAPE '\\'");
      params.add(LikePattern.contains(query.operator().trim()));
    }
    if (query.type() != null) {
      sql.append(" AND type = ?");
      params.add(query.type().name());
    }
    if (query.itemId() != null) {
      sql.append(" AND item_id = ?");
      params.add(query.itemId());
    }
    sql.append(" ORDER BY time DESC, id DESC LIMIT ?");
    params.add(limit);
    return db.query(sql.toString(), LogRepository::map, params.toArray());
  }

  /** 日志总数。 */
  public long count() {
    return db.queryLong("SELECT COUNT(*) FROM operation_logs");
  }

  static OperationLog map(ResultSet rs) throws SQLException {
    long operator = rs.getLong("operator_id");
    Long operatorId = rs.wasNull() ? null : operator;
    long item = rs.getLong("item_id");
    Long itemId = rs.wasNull() ? null : item;
    return new OperationLog(rs.getLong("id"), operatorId, rs.getString("operator_name"),
        LogType.valueOf(rs.getString("type")), rs.getString("target_type"),
        rs.getLong("target_id"), itemId, rs.getString("from_status"),
        rs.getString("to_status"), rs.getString("reason"), Times.parse(rs.getString("time")));
  }
}
