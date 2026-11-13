package com.campusmarket.repository;

import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.Report;
import com.campusmarket.model.ReportStatus;
import com.campusmarket.util.Times;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 举报表的读写。
 */
public class ReportRepository {

  private static final String SELECT = "SELECT r.*, i.title AS item_title,"
      + " i.status AS item_status, u.nickname AS reporter_name FROM reports r"
      + " JOIN items i ON i.id = r.item_id JOIN users u ON u.id = r.reporter_id";

  private final Database db;

  /** 创建举报仓库。 */
  public ReportRepository(Database db) {
    this.db = db;
  }

  /**
   * 新增举报。
   *
   * @return 新举报编号
   * @throws Database.UniqueViolationException 同一用户对同一商品已有未处理举报时
   */
  public long insert(long itemId, long reporterId, String reason, String description,
      LocalDateTime now) {
    return db.insert("INSERT INTO reports (item_id, reporter_id, reason, description, status,"
        + " create_time) VALUES (?, ?, ?, ?, 'PENDING', ?)",
        itemId, reporterId, reason, description, Times.format(now));
  }

  /** 按编号查找。 */
  public Optional<Report> findById(long id) {
    return db.queryOne(SELECT + " WHERE r.id = ?", ReportRepository::map, id);
  }

  /** 指定状态的举报，最早提交的在前。 */
  public List<Report> findByStatus(ReportStatus status) {
    return db.query(SELECT + " WHERE r.status = ? ORDER BY r.create_time, r.id",
        ReportRepository::map, status.name());
  }

  /** 全部举报，最新的在前。 */
  public List<Report> findAll() {
    return db.query(SELECT + " ORDER BY r.create_time DESC, r.id DESC", ReportRepository::map);
  }

  /** 某商品上全部未处理举报。 */
  public List<Report> findPendingByItem(long itemId) {
    return db.query(SELECT + " WHERE r.item_id = ? AND r.status = 'PENDING'",
        ReportRepository::map, itemId);
  }

  /** 该用户是否已对该商品有未处理的举报。 */
  public boolean existsPending(long itemId, long reporterId) {
    return db.queryLong("SELECT COUNT(*) FROM reports WHERE item_id = ? AND reporter_id = ?"
        + " AND status = 'PENDING'", itemId, reporterId) > 0;
  }

  /**
   * 处理举报：仅当当前仍为待处理时更新。
   *
   * @return 是否更新成功
   */
  public boolean markHandled(long id, ReportStatus status, String result, long handlerId,
      LocalDateTime now) {
    return db.update("UPDATE reports SET status = ?, result = ?, handler_id = ?,"
        + " handle_time = ? WHERE id = ? AND status = 'PENDING'",
        status.name(), result, handlerId, Times.format(now), id) == 1;
  }

  static Report map(ResultSet rs) throws SQLException {
    long handler = rs.getLong("handler_id");
    Long handlerId = rs.wasNull() ? null : handler;
    return new Report(rs.getLong("id"), rs.getLong("item_id"), rs.getString("item_title"),
        ItemStatus.valueOf(rs.getString("item_status")), rs.getLong("reporter_id"),
        rs.getString("reporter_name"), rs.getString("reason"), rs.getString("description"),
        ReportStatus.valueOf(rs.getString("status")), rs.getString("result"), handlerId,
        Times.parse(rs.getString("create_time")), Times.parse(rs.getString("handle_time")));
  }
}
