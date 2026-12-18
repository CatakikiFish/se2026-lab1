package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.TestSupport;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.LogQuery;
import com.campusmarket.model.LogType;
import com.campusmarket.model.OperationLog;
import com.campusmarket.model.PlatformStats;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.UserStats;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * REQ-011 统计与 REQ-012 操作日志。
 */
class StatsAndLogServiceTest extends TestSupport {

  private Reservation trade(Item item) {
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    app.reservations().confirm(seller, r.id());
    return app.reservations().complete(buyer, r.id());
  }

  @Test
  void platformStatsCountOnlyCompletedTrades() {
    trade(publishedItem("计算器", Category.DIGITAL, "95"));
    trade(publishedItem("耳机", Category.DIGITAL, "150.50"));
    trade(publishedItem("教材", Category.BOOKS, "35"));
    Item cancelled = publishedItem("台灯", Category.DAILY, "68");
    Reservation r = app.reservations().reserve(buyer, cancelled.id(), cancelled.version(), null);
    app.reservations().cancel(buyer, r.id());
    Item waiting = publishedItem("篮球", Category.SPORTS, "60");
    app.reservations().reserve(other, waiting.id(), waiting.version(), null);

    PlatformStats all = app.stats().platformStats(admin, null, null, null, null);
    assertEquals(5, all.totalItems());
    assertEquals(3, all.completedCount());
    assertEquals(new BigDecimal("280.50"), all.completedAmount());
    assertEquals(1, all.activeReservations());
    assertEquals(Category.values().length, all.rows().size());

    PlatformStats digital = app.stats().platformStats(admin, Category.DIGITAL, null, null, null);
    assertEquals(1, digital.rows().size());
    assertEquals(2, digital.completedCount());
    assertEquals(new BigDecimal("245.50"), digital.completedAmount());

    PlatformStats completedOnly = app.stats().platformStats(admin, null, ItemStatus.COMPLETED,
        null, null);
    assertEquals(3, completedOnly.totalItems());
  }

  @Test
  void emptyRangeShowsZeroInsteadOfError() {
    trade(publishedItem());
    LocalDate future = LocalDate.of(2030, 1, 1);
    PlatformStats stats = app.stats().platformStats(admin, Category.CLOTHING, null, future,
        future.plusDays(1));
    assertEquals(0, stats.totalItems());
    assertEquals(0, stats.completedCount());
    assertEquals(new BigDecimal("0.00"), stats.completedAmount());
    assertBusiness(ErrorCode.VALIDATION, () -> app.stats().platformStats(admin, null, null,
        future, future.minusDays(1)));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.stats().platformStats(buyer, null, null,
        null, null));
  }

  @Test
  void dateRangeUsesCompletionDay() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    app.reservations().confirm(seller, r.id());
    clock.advance(Duration.ofDays(3));
    app.reservations().complete(buyer, r.id());
    LocalDate day = LocalDate.of(2026, 11, 13);
    assertEquals(1, app.stats().platformStats(admin, null, null, day, day).completedCount());
    assertEquals(0, app.stats().platformStats(admin, null, null, day.minusDays(3),
        day.minusDays(1)).completedCount());
  }

  @Test
  void userStatsForSellerAndBuyer() {
    trade(publishedItem("计算器", Category.DIGITAL, "95"));
    trade(publishedItem("教材", Category.BOOKS, "35"));
    publishedItem("在售", Category.BOOKS, "10");
    app.items().saveDraft(seller, form("草稿", Category.BOOKS, "1"), null);

    UserStats sellerStats = app.stats().userStats(seller);
    assertEquals(2, sellerStats.soldCount());
    assertEquals(new BigDecimal("130.00"), sellerStats.soldAmount());
    assertEquals(1, sellerStats.countOf(ItemStatus.PUBLISHED));
    assertEquals(1, sellerStats.countOf(ItemStatus.DRAFT));
    assertEquals(2, sellerStats.countOf(ItemStatus.COMPLETED));

    UserStats buyerStats = app.stats().userStats(buyer);
    assertEquals(2, buyerStats.reservedCount());
    assertEquals(2, buyerStats.boughtCount());
    assertEquals(new BigDecimal("130.00"), buyerStats.spentAmount());
    assertEquals(0, app.stats().userStats(other).boughtCount());
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.stats().userStats(admin));
  }

  @Test
  void fullLifecycleIsTraceableByItemId() {
    Item item = app.items().publish(seller, form("全流程", Category.BOOKS, "20"), null);
    item = app.items().review(admin, item.id(), true, "", item.version());
    Reservation first = app.reservations().reserve(buyer, item.id(), item.version(), null);
    app.reservations().cancel(buyer, first.id());
    Item again = app.items().get(item.id());
    Reservation second = app.reservations().reserve(other, item.id(), again.version(), null);
    app.reservations().confirm(seller, second.id());
    app.reservations().complete(other, second.id());

    List<OperationLog> logs = app.logs().query(admin, new LogQuery(null, null, null, null,
        item.id()));
    List<LogType> types = logs.stream().map(OperationLog::type).toList().reversed();
    assertEquals(List.of(LogType.SUBMIT_REVIEW, LogType.REVIEW_PASS, LogType.RESERVE,
        LogType.CANCEL, LogType.RESERVE, LogType.CONFIRM, LogType.COMPLETE), types);
    OperationLog last = logs.get(0);
    assertEquals("已确认", last.fromStatus());
    assertEquals("已完成", last.toStatus());
    assertTrue(last.operatorName().contains("陈同学"));
  }

  @Test
  void failedOperationLeavesNoLog() {
    Item item = publishedItem();
    long before = app.db().queryLong("SELECT COUNT(*) FROM operation_logs");
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> app.reservations().reserve(seller, item.id(), item.version(), null));
    assertBusiness(ErrorCode.CONFLICT, () -> {
      app.reservations().reserve(buyer, item.id(), item.version(), null);
      app.reservations().reserve(other, item.id(), item.version(), null);
    });
    assertEquals(before + 1, app.db().queryLong("SELECT COUNT(*) FROM operation_logs"));
  }

  @Test
  void logQueryFilters() {
    Item item = publishedItem();
    final Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    clock.advance(Duration.ofHours(48));
    app.reservations().releaseExpired();

    assertEquals(1, app.logs().query(admin, new LogQuery(null, null, null, LogType.EXPIRE,
        null)).size());
    List<OperationLog> system = app.logs().query(admin, new LogQuery(null, null,
        LogService.SYSTEM, null, null));
    assertEquals(1, system.size());
    assertEquals(r.id(), system.get(0).targetId());
    assertTrue(app.logs().query(admin, new LogQuery(null, null, "王同学", null, null)).stream()
        .allMatch(l -> l.operatorName().contains("王同学")));
    LocalDate day = LocalDate.of(2026, 11, 12);
    assertEquals(1, app.logs().query(admin, new LogQuery(day, day, null, null, null)).size());
    assertBusiness(ErrorCode.VALIDATION, () -> app.logs().query(admin, new LogQuery(day,
        day.minusDays(1), null, null, null)));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.logs().query(buyer, LogQuery.all()));
  }

  /** 实验四修复：操作人条件中的 % 和 _ 按普通字符匹配。 */
  @Test
  void operatorWildcardsAreMatchedLiterally() {
    publishedItem();
    assertTrue(app.logs().query(admin, new LogQuery(null, null, "_", null, null)).isEmpty());
    assertTrue(app.logs().query(admin, new LogQuery(null, null, "%", null, null)).isEmpty());
    assertTrue(app.logs().query(admin, new LogQuery(null, null, "林_学", null, null)).isEmpty());
    // 林同学有注册和提交审核两条日志
    assertEquals(2, app.logs().query(admin, new LogQuery(null, null, "林同学", null, null))
        .size());
  }
}
