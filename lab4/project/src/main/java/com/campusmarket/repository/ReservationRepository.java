package com.campusmarket.repository;

import com.campusmarket.model.CancelType;
import com.campusmarket.model.Category;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.ReservationStatus;
import com.campusmarket.util.Money;
import com.campusmarket.util.Times;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 预约表的读写。
 */
public class ReservationRepository {

  private static final String SELECT = "SELECT r.*, i.title AS item_title,"
      + " b.nickname AS buyer_name, s.nickname AS seller_name FROM reservations r"
      + " JOIN items i ON i.id = r.item_id"
      + " JOIN users b ON b.id = r.buyer_id"
      + " JOIN users s ON s.id = r.seller_id";

  private final Database db;

  /** 创建预约仓库。 */
  public ReservationRepository(Database db) {
    this.db = db;
  }

  /**
   * 新增一条“待卖家确认”的预约。
   *
   * @return 新预约编号
   * @throws Database.UniqueViolationException 该商品已存在有效预约时
   */
  public long insertWaiting(long itemId, long buyerId, long sellerId, BigDecimal price,
      LocalDateTime now, LocalDateTime expireTime) {
    return db.insert("INSERT INTO reservations (item_id, buyer_id, seller_id, price_cents,"
        + " status, create_time, expire_time) VALUES (?, ?, ?, ?, ?, ?, ?)",
        itemId, buyerId, sellerId, Money.toCents(price), ReservationStatus.WAITING.name(),
        Times.format(now), Times.format(expireTime));
  }

  /** 按编号查找。 */
  public Optional<Reservation> findById(long id) {
    return db.queryOne(SELECT + " WHERE r.id = ?", ReservationRepository::map, id);
  }

  /** 查找商品当前的有效预约。 */
  public Optional<Reservation> findActiveByItem(long itemId) {
    return db.queryOne(SELECT + " WHERE r.item_id = ? AND r.status IN ('WAITING', 'CONFIRMED')",
        ReservationRepository::map, itemId);
  }

  /** 买家发起的全部预约，最新的在前。 */
  public List<Reservation> findByBuyer(long buyerId) {
    return db.query(SELECT + " WHERE r.buyer_id = ? ORDER BY r.create_time DESC, r.id DESC",
        ReservationRepository::map, buyerId);
  }

  /** 卖家收到的全部预约，最新的在前。 */
  public List<Reservation> findBySeller(long sellerId) {
    return db.query(SELECT + " WHERE r.seller_id = ? ORDER BY r.create_time DESC, r.id DESC",
        ReservationRepository::map, sellerId);
  }

  /** 截至 now 已超过确认期限、仍在等待卖家确认的预约。 */
  public List<Reservation> findExpired(LocalDateTime now) {
    return db.query(SELECT + " WHERE r.status = 'WAITING' AND r.expire_time <= ?"
        + " ORDER BY r.expire_time", ReservationRepository::map, Times.format(now));
  }

  /** 卖家确认，预约从 WAITING 改为 CONFIRMED。 */
  public boolean markConfirmed(long id, LocalDateTime now) {
    return db.update("UPDATE reservations SET status = 'CONFIRMED', confirm_time = ?"
        + " WHERE id = ? AND status = 'WAITING'", Times.format(now), id) == 1;
  }

  /** 买家确认完成，预约从 CONFIRMED 改为 COMPLETED。 */
  public boolean markCompleted(long id, LocalDateTime now) {
    return db.update("UPDATE reservations SET status = 'COMPLETED', finish_time = ?"
        + " WHERE id = ? AND status = 'CONFIRMED'", Times.format(now), id) == 1;
  }

  /**
   * 取消预约：仅当当前状态为 from 时更新为 CANCELLED。
   *
   * @return 是否更新成功
   */
  public boolean markCancelled(long id, ReservationStatus from, CancelType type, String reason,
      LocalDateTime now) {
    return db.update("UPDATE reservations SET status = 'CANCELLED', cancel_type = ?,"
        + " reason = ?, finish_time = ? WHERE id = ? AND status = ?",
        type.name(), reason, Times.format(now), id, from.name()) == 1;
  }

  /** 卖家维度：已完成件数。 */
  public long countCompletedBySeller(long sellerId) {
    return db.queryLong("SELECT COUNT(*) FROM reservations WHERE seller_id = ?"
        + " AND status = 'COMPLETED'", sellerId);
  }

  /** 卖家维度：已完成总金额。 */
  public BigDecimal sumCompletedBySeller(long sellerId) {
    return Money.fromCents(db.queryLong("SELECT COALESCE(SUM(price_cents), 0) FROM reservations"
        + " WHERE seller_id = ? AND status = 'COMPLETED'", sellerId));
  }

  /** 买家维度：预约成功（被卖家确认过）的次数，包括已确认和已完成的。 */
  public long countConfirmedByBuyer(long buyerId) {
    return db.queryLong("SELECT COUNT(*) FROM reservations WHERE buyer_id = ?"
        + " AND confirm_time IS NOT NULL", buyerId);
  }

  /** 买家维度：已完成次数。 */
  public long countCompletedByBuyer(long buyerId) {
    return db.queryLong("SELECT COUNT(*) FROM reservations WHERE buyer_id = ?"
        + " AND status = 'COMPLETED'", buyerId);
  }

  /** 买家维度：累计消费金额。 */
  public BigDecimal sumCompletedByBuyer(long buyerId) {
    return Money.fromCents(db.queryLong("SELECT COALESCE(SUM(price_cents), 0) FROM reservations"
        + " WHERE buyer_id = ? AND status = 'COMPLETED'", buyerId));
  }

  /** 当前有效预约总数。 */
  public long countActive() {
    return db.queryLong("SELECT COUNT(*) FROM reservations"
        + " WHERE status IN ('WAITING', 'CONFIRMED')");
  }

  /**
   * 按分类统计已完成交易的件数与金额（单位：分）。
   *
   * @param category 分类过滤，为 null 时不限
   * @param from 成交时间下限（含），为 null 时不限
   * @param to 成交时间上限（不含），为 null 时不限
   * @return 每个分类对应的 [件数, 金额（分）]
   */
  public Map<Category, long[]> completedByCategory(Category category, LocalDateTime from,
      LocalDateTime to) {
    StringBuilder sql = new StringBuilder("SELECT i.category, COUNT(*) AS n,"
        + " SUM(r.price_cents) AS amount FROM reservations r JOIN items i ON i.id = r.item_id"
        + " WHERE r.status = 'COMPLETED'");
    List<Object> params = new ArrayList<>();
    if (category != null) {
      sql.append(" AND i.category = ?");
      params.add(category.name());
    }
    if (from != null) {
      sql.append(" AND r.finish_time >= ?");
      params.add(Times.format(from));
    }
    if (to != null) {
      sql.append(" AND r.finish_time < ?");
      params.add(Times.format(to));
    }
    sql.append(" GROUP BY i.category");
    Map<Category, long[]> result = new EnumMap<>(Category.class);
    db.query(sql.toString(), rs -> result.put(Category.valueOf(rs.getString("category")),
        new long[] {rs.getLong("n"), rs.getLong("amount")}), params.toArray());
    return result;
  }

  static Reservation map(ResultSet rs) throws SQLException {
    String cancelType = rs.getString("cancel_type");
    return new Reservation(rs.getLong("id"), rs.getLong("item_id"), rs.getString("item_title"),
        rs.getLong("buyer_id"), rs.getString("buyer_name"), rs.getLong("seller_id"),
        rs.getString("seller_name"), Money.fromCents(rs.getLong("price_cents")),
        ReservationStatus.valueOf(rs.getString("status")),
        cancelType == null ? null : CancelType.valueOf(cancelType), rs.getString("reason"),
        Times.parse(rs.getString("create_time")), Times.parse(rs.getString("expire_time")),
        Times.parse(rs.getString("confirm_time")), Times.parse(rs.getString("finish_time")));
  }
}
