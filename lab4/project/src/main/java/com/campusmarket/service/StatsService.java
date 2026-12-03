package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.Category;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.PlatformStats;
import com.campusmarket.model.User;
import com.campusmarket.model.UserStats;
import com.campusmarket.repository.Database;
import com.campusmarket.repository.ItemRepository;
import com.campusmarket.repository.ReservationRepository;
import com.campusmarket.util.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 统计服务（REQ-011）。只有“已完成”的预约计入成交件数与金额。
 */
public class StatsService {

  private final Database db;
  private final ItemRepository items;
  private final ReservationRepository reservations;

  /** 创建统计服务。 */
  public StatsService(Database db, ItemRepository items, ReservationRepository reservations) {
    this.db = db;
    this.items = items;
    this.reservations = reservations;
  }

  /**
   * 平台统计。
   *
   * @param category 分类过滤，为 null 时统计全部分类
   * @param status 商品状态过滤，只影响商品总数，为 null 时不限
   * @param from 起始日期（含），为 null 时不限
   * @param to 截止日期（含），为 null 时不限
   * @return 统计结果
   */
  public PlatformStats platformStats(User admin, Category category, ItemStatus status,
      LocalDate from, LocalDate to) {
    Guards.requireAdmin(admin);
    if (from != null && to != null && from.isAfter(to)) {
      throw BusinessException.validation("起始日期不能晚于截止日期");
    }
    LocalDateTime start = from == null ? null : from.atStartOfDay();
    LocalDateTime end = to == null ? null : to.plusDays(1).atStartOfDay();
    return db.inTransaction(() -> {
      Map<Category, Long> counts = items.countByCategory(status, start, end);
      Map<Category, long[]> completed = reservations.completedByCategory(category, start, end);
      List<PlatformStats.CategoryRow> rows = new ArrayList<>();
      long totalItems = 0;
      long totalCompleted = 0;
      long totalCents = 0;
      for (Category c : Category.values()) {
        if (category != null && c != category) {
          continue;
        }
        long itemCount = counts.getOrDefault(c, 0L);
        long[] done = completed.getOrDefault(c, new long[] {0, 0});
        rows.add(new PlatformStats.CategoryRow(c, itemCount, done[0], Money.fromCents(done[1])));
        totalItems += itemCount;
        totalCompleted += done[0];
        totalCents += done[1];
      }
      return new PlatformStats(totalItems, totalCompleted, Money.fromCents(totalCents),
          reservations.countActive(), rows);
    });
  }

  /**
   * 个人统计：作为卖家与作为买家的汇总数据。
   *
   * @return 统计结果
   */
  public UserStats userStats(User actor) {
    Guards.requireTrader(actor);
    return db.inTransaction(() -> {
      Map<ItemStatus, Long> byStatus = items.countBySellerGroupByStatus(actor.id());
      long sold = reservations.countCompletedBySeller(actor.id());
      BigDecimal soldAmount = reservations.sumCompletedBySeller(actor.id());
      long reserved = reservations.countConfirmedByBuyer(actor.id());
      long bought = reservations.countCompletedByBuyer(actor.id());
      BigDecimal spent = reservations.sumCompletedByBuyer(actor.id());
      return new UserStats(byStatus, sold, soldAmount, reserved, bought, spent);
    });
  }
}
