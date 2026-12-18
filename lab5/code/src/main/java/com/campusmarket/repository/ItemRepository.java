package com.campusmarket.repository;

import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemQuery;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.PageResult;
import com.campusmarket.util.Money;
import com.campusmarket.util.Times;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 商品表的读写。所有状态变更都带“原状态”条件，部分带版本号条件，用来实现乐观锁。
 */
public class ItemRepository {

  private static final String SELECT = "SELECT i.*, u.nickname AS seller_name FROM items i"
      + " JOIN users u ON u.id = i.seller_id";

  private final Database db;

  /** 创建商品仓库。 */
  public ItemRepository(Database db) {
    this.db = db;
  }

  /**
   * 新增商品。
   *
   * @return 新商品编号
   */
  public long insert(long sellerId, String title, Category category, BigDecimal price,
      String quality, String description, List<String> images, ItemStatus status,
      LocalDateTime now) {
    String time = Times.format(now);
    return db.insert("INSERT INTO items (seller_id, title, category, price_cents, quality,"
        + " description, images, status, version, created_at, updated_at)"
        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)",
        sellerId, title, category.name(), Money.toCents(price), quality, description,
        String.join("\n", images), status.name(), time, time);
  }

  /** 按编号查找，管理员已删除的商品视为不存在。 */
  public Optional<Item> findById(long id) {
    return db.queryOne(SELECT + " WHERE i.id = ? AND i.removed_at IS NULL", ItemRepository::map,
        id);
  }

  /** 全部未删除的商品，按编号升序。 */
  public List<Item> findAllPresent() {
    return db.query(SELECT + " WHERE i.removed_at IS NULL ORDER BY i.id", ItemRepository::map);
  }

  /**
   * 只修改价格，其他内容和状态保持不变。仅当版本号与 expectedVersion 一致时才会成功。
   *
   * @return 是否修改成功
   */
  public boolean updatePrice(long id, int expectedVersion, BigDecimal price, LocalDateTime now) {
    return db.update("UPDATE items SET price_cents = ?, version = version + 1, updated_at = ?"
        + " WHERE id = ? AND version = ? AND removed_at IS NULL",
        Money.toCents(price), Times.format(now), id, expectedVersion) == 1;
  }

  /**
   * 管理员删除商品：保留记录供日志追溯，状态置为已下架并记下删除时间，之后按不存在处理。
   *
   * @return 是否删除成功
   */
  public boolean markRemoved(long id, String reason, LocalDateTime now) {
    String time = Times.format(now);
    return db.update("UPDATE items SET status = ?, off_reason = ?, removed_at = ?,"
        + " version = version + 1, updated_at = ? WHERE id = ? AND removed_at IS NULL",
        ItemStatus.OFF_SHELF.name(), reason, time, time, id) == 1;
  }

  /**
   * 修改商品内容，同时把状态设为 newStatus。仅当版本号与 expectedVersion 一致时才会成功。
   *
   * @return 是否修改成功
   */
  public boolean updateContent(long id, int expectedVersion, String title, Category category,
      BigDecimal price, String quality, String description, List<String> images,
      ItemStatus newStatus, LocalDateTime now) {
    int rows = db.update("UPDATE items SET title = ?, category = ?, price_cents = ?,"
        + " quality = ?, description = ?, images = ?, status = ?, version = version + 1,"
        + " updated_at = ? WHERE id = ? AND version = ?",
        title, category.name(), Money.toCents(price), quality, description,
        String.join("\n", images), newStatus.name(), Times.format(now), id, expectedVersion);
    return rows == 1;
  }

  /**
   * 状态流转：只有当前状态为 from（且版本号匹配，若给出）时才更新为 to。
   *
   * @param expectedVersion 页面上看到的版本号，为 null 时不校验版本
   * @return 是否更新成功
   */
  public boolean transit(long id, ItemStatus from, ItemStatus to, Integer expectedVersion,
      LocalDateTime now) {
    String sql = "UPDATE items SET status = ?, version = version + 1, updated_at = ?"
        + " WHERE id = ? AND status = ?";
    if (expectedVersion == null) {
      return db.update(sql, to.name(), Times.format(now), id, from.name()) == 1;
    }
    return db.update(sql + " AND version = ?", to.name(), Times.format(now), id, from.name(),
        expectedVersion) == 1;
  }

  /** 记录审核驳回理由。 */
  public void setRejectReason(long id, String reason) {
    db.update("UPDATE items SET reject_reason = ? WHERE id = ?", reason, id);
  }

  /** 记录下架原因。 */
  public void setOffReason(long id, String reason) {
    db.update("UPDATE items SET off_reason = ? WHERE id = ?", reason, id);
  }

  /**
   * 组合条件分页查询。
   *
   * @param query 查询条件，价格区间需已校验
   * @return 分页结果
   */
  public PageResult<Item> search(ItemQuery query) {
    StringBuilder where = new StringBuilder(" WHERE i.status IN (");
    List<Object> params = new ArrayList<>();
    where.append(query.statuses().stream().map(s -> "?").collect(Collectors.joining(", ")));
    where.append(")");
    query.statuses().forEach(s -> params.add(s.name()));
    if (!query.keyword().isEmpty()) {
      String like = LikePattern.contains(query.keyword());
      where.append(" AND (i.title LIKE ? ESCAPE '\\' OR i.description LIKE ? ESCAPE '\\')");
      params.add(like);
      params.add(like);
    }
    if (query.category() != null) {
      where.append(" AND i.category = ?");
      params.add(query.category().name());
    }
    if (query.minPrice() != null) {
      where.append(" AND i.price_cents >= ?");
      params.add(Money.toCents(query.minPrice()));
    }
    if (query.maxPrice() != null) {
      where.append(" AND i.price_cents <= ?");
      params.add(Money.toCents(query.maxPrice()));
    }
    String order = switch (query.sort()) {
      case PRICE_ASC -> " ORDER BY i.price_cents ASC, i.id DESC";
      case PRICE_DESC -> " ORDER BY i.price_cents DESC, i.id DESC";
      default -> " ORDER BY i.created_at DESC, i.id DESC";
    };
    return db.inTransaction(() -> {
      long total = db.queryLong("SELECT COUNT(*) FROM items i" + where, params.toArray());
      List<Object> pageParams = new ArrayList<>(params);
      pageParams.add(query.size());
      pageParams.add((long) (query.page() - 1) * query.size());
      List<Item> rows = db.query(SELECT + where + order + " LIMIT ? OFFSET ?",
          ItemRepository::map, pageParams.toArray());
      return new PageResult<>(rows, total, query.page(), query.size());
    });
  }

  /** 某个卖家发布的全部商品，最近修改的在前。 */
  public List<Item> findBySeller(long sellerId) {
    return db.query(SELECT + " WHERE i.seller_id = ? ORDER BY i.updated_at DESC, i.id DESC",
        ItemRepository::map, sellerId);
  }

  /** 某个状态下的全部商品，最早提交的在前。 */
  public List<Item> findByStatus(ItemStatus status) {
    return db.query(SELECT + " WHERE i.status = ? ORDER BY i.updated_at ASC, i.id ASC",
        ItemRepository::map, status.name());
  }

  /** 卖家各状态商品数。 */
  public Map<ItemStatus, Long> countBySellerGroupByStatus(long sellerId) {
    Map<ItemStatus, Long> counts = new EnumMap<>(ItemStatus.class);
    db.query("SELECT status, COUNT(*) AS n FROM items WHERE seller_id = ? GROUP BY status",
        rs -> counts.put(ItemStatus.valueOf(rs.getString("status")), rs.getLong("n")),
        sellerId);
    return counts;
  }

  /**
   * 按分类统计商品数，可选按状态与创建时间过滤。
   *
   * @param status 状态，为 null 时不限
   * @param from 起始时间（含），为 null 时不限
   * @param to 截止时间（不含），为 null 时不限
   */
  public Map<Category, Long> countByCategory(ItemStatus status, LocalDateTime from,
      LocalDateTime to) {
    StringBuilder sql = new StringBuilder(
        "SELECT category, COUNT(*) AS n FROM items WHERE 1 = 1");
    List<Object> params = new ArrayList<>();
    if (status != null) {
      sql.append(" AND status = ?");
      params.add(status.name());
    }
    if (from != null) {
      sql.append(" AND created_at >= ?");
      params.add(Times.format(from));
    }
    if (to != null) {
      sql.append(" AND created_at < ?");
      params.add(Times.format(to));
    }
    sql.append(" GROUP BY category");
    Map<Category, Long> counts = new EnumMap<>(Category.class);
    db.query(sql.toString(),
        rs -> counts.put(Category.valueOf(rs.getString("category")), rs.getLong("n")),
        params.toArray());
    return counts;
  }

  static Item map(ResultSet rs) throws SQLException {
    String images = rs.getString("images");
    List<String> imageList = images == null || images.isBlank()
        ? List.of() : Arrays.asList(images.split("\n"));
    return new Item(rs.getLong("id"), rs.getLong("seller_id"), rs.getString("seller_name"),
        rs.getString("title"), Category.valueOf(rs.getString("category")),
        Money.fromCents(rs.getLong("price_cents")), rs.getString("quality"),
        rs.getString("description"), imageList, ItemStatus.valueOf(rs.getString("status")),
        rs.getString("reject_reason"), rs.getString("off_reason"), rs.getInt("version"),
        Times.parse(rs.getString("created_at")), Times.parse(rs.getString("updated_at")));
  }
}
