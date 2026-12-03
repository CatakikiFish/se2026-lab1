package com.campusmarket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.CancelType;
import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.ItemQuery;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.LogQuery;
import com.campusmarket.model.LogType;
import com.campusmarket.model.OperationLog;
import com.campusmarket.model.PlatformStats;
import com.campusmarket.model.Report;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.ReservationStatus;
import com.campusmarket.model.Role;
import com.campusmarket.model.User;
import com.campusmarket.repository.Database;
import com.campusmarket.repository.ItemRepository;
import com.campusmarket.repository.LogRepository;
import com.campusmarket.repository.RequestRepository;
import com.campusmarket.repository.ReservationRepository;
import com.campusmarket.repository.UserRepository;
import com.campusmarket.service.AuthService;
import com.campusmarket.service.ItemService;
import com.campusmarket.service.LogService;
import com.campusmarket.service.PasswordHasher;
import com.campusmarket.service.ReservationService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/**
 * 集成测试：按自底向上的顺序，把数据访问层、业务层和整个应用逐层组装起来，验证一次完整的
 * 二手交易流程。三步都使用真实的 SQLite 内存数据库，不使用桩或模拟对象。
 *
 * <ol>
 *   <li>数据访问层：Database 与各 Repository 直接读写数据库。</li>
 *   <li>业务层：在第一步的 Repository 之上手工组装认证、商品、预约和日志服务，走完一次交易。</li>
 *   <li>整个应用：通过 AppContext 组装全部服务并写入演示数据，验证举报、超时释放和统计。</li>
 * </ol>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TradeFlowIntegrationTest {

  private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String MEMORY_DB = "jdbc:sqlite::memory:";

  @Test
  @Order(1)
  void step1RepositoriesOnRealDatabase() {
    try (Database db = Database.open(MEMORY_DB)) {
      UserRepository users = new UserRepository(db);
      ItemRepository items = new ItemRepository(db);
      final ReservationRepository reservations = new ReservationRepository(db);
      long seller = users.insert("251840001", "林同学", "hash", "微信 lin", Role.USER, START);
      final long buyer = users.insert("251840002", "王同学", "hash", "微信 wang", Role.USER, START);

      long itemId = items.insert(seller, "计算器", Category.DIGITAL, new BigDecimal("95.50"),
          "九成新", "描述", List.of("a.png", "b.png"), ItemStatus.PUBLISHED, START);
      Item item = items.findById(itemId).orElseThrow();
      assertEquals(new BigDecimal("95.50"), item.price());
      assertEquals(List.of("a.png", "b.png"), item.images());
      assertEquals("林同学", item.sellerName());

      // 乐观锁：版本号不一致时状态不变
      assertFalse(items.transit(itemId, ItemStatus.PUBLISHED, ItemStatus.RESERVED, 5, START));
      assertTrue(items.transit(itemId, ItemStatus.PUBLISHED, ItemStatus.RESERVED, 0, START));
      assertEquals(1, items.findById(itemId).orElseThrow().version());

      // 唯一索引：同一商品只能有一条有效预约
      reservations.insertWaiting(itemId, buyer, seller, item.price(), START,
          START.plusHours(48));
      assertThrows(Database.UniqueViolationException.class,
          () -> reservations.insertWaiting(itemId, buyer, seller, item.price(), START,
              START.plusHours(48)));
      assertTrue(reservations.findExpired(START.plusHours(47)).isEmpty());
      assertEquals(1, reservations.findExpired(START.plusHours(48)).size());

      // 事务：中途失败时已经执行的修改全部回滚
      assertThrows(IllegalStateException.class, () -> db.run(() -> {
        items.setOffReason(itemId, "不应保存");
        throw new IllegalStateException("模拟失败");
      }));
      assertNull(items.findById(itemId).orElseThrow().offReason());
    }
  }

  @Test
  @Order(2)
  void step2ServicesOnTopOfRepositories() {
    MutableClock clock = new MutableClock(START);
    try (Database db = Database.open(MEMORY_DB)) {
      UserRepository userRepo = new UserRepository(db);
      ItemRepository itemRepo = new ItemRepository(db);
      RequestRepository requestRepo = new RequestRepository(db);
      LogService logs = new LogService(new LogRepository(db), clock);
      AuthService auth = new AuthService(db, userRepo, logs, new PasswordHasher(), clock);
      ItemService items = new ItemService(db, itemRepo, requestRepo, logs, clock);
      final ReservationService reservations = new ReservationService(db, itemRepo,
          new ReservationRepository(db), userRepo, requestRepo, logs, clock);

      final User admin = auth.createAdmin("admin", "管理员", "Admin123");
      final User seller = auth.register("251840001", "林同学", "abc123", "微信 lin");
      final User buyer = auth.register("251840002", "王同学", "abc123", "微信 wang");
      final User other = auth.register("13800138000", "陈同学", "abc123", "手机 13800138000");
      assertEquals(seller.id(), auth.login("251840001", "abc123").user().id());

      // 发布：同一个请求编号重复提交只生成一件商品
      ItemForm form = new ItemForm("计算器", Category.DIGITAL, "95", "九成新", "描述", List.of());
      Item pending = items.publish(seller, form, "req-publish-1");
      assertEquals(pending.id(), items.publish(seller, form, "req-publish-1").id());
      Item item = items.review(admin, pending.id(), true, "", pending.version());
      assertEquals(ItemStatus.PUBLISHED, item.status());

      // 预约：第二个买家被拒绝；卖家确认前看不到联系方式
      Reservation r = reservations.reserve(buyer, item.id(), item.version(), "req-reserve-1");
      BusinessException taken = assertThrows(BusinessException.class,
          () -> reservations.reserve(other, item.id(), item.version(), null));
      assertEquals(ErrorCode.CONFLICT, taken.code());
      assertThrows(BusinessException.class, () -> reservations.counterpartContact(buyer, r.id()));
      reservations.confirm(seller, r.id());
      assertEquals("微信 lin", reservations.counterpartContact(buyer, r.id()));

      // 完成：预约和商品都进入终态，日志记录了完整链路
      assertEquals(ReservationStatus.COMPLETED, reservations.complete(buyer, r.id()).status());
      assertEquals(ItemStatus.COMPLETED, items.get(item.id()).status());
      List<LogType> chain = logs.query(admin, new LogQuery(null, null, null, null, item.id()))
          .stream().map(OperationLog::type).toList().reversed();
      assertEquals(List.of(LogType.SUBMIT_REVIEW, LogType.REVIEW_PASS, LogType.RESERVE,
          LogType.CONFIRM, LogType.COMPLETE), chain);
    }
  }

  @Test
  @Order(3)
  void step3WholeApplication() {
    MutableClock clock = new MutableClock(START);
    try (AppContext app = AppContext.open(MEMORY_DB, clock)) {
      assertTrue(DemoData.seedIfEmpty(app));
      assertFalse(DemoData.seedIfEmpty(app));
      final User admin = app.auth().login("admin", "Admin123").user();
      final User lin = app.auth().login("251840001", "abc123").user();
      final User zhou = app.auth().login("251840004", "abc123").user();
      final User chen = app.auth().login("13800138003", "abc123").user();

      // 演示数据：1 笔已完成交易（篮球 60 元），2 条进行中的预约
      PlatformStats before = app.stats().platformStats(admin, null, null, null, null);
      assertEquals(1, before.completedCount());
      assertEquals(new BigDecimal("60.00"), before.completedAmount());
      assertEquals(2, before.activeReservations());

      // 举报属实：商品违规下架，同时终止商品上的有效预约
      Item mouse = find(app, "静音无线鼠标");
      Reservation r = app.reservations().reserve(zhou, mouse.id(), mouse.version(), null);
      Report report = app.reports().submit(lin, mouse.id(), "虚假信息", "图片与实物不符");
      app.reports().handle(admin, report.id(), true, "核实属实");
      assertEquals(ItemStatus.OFF_SHELF, app.items().get(mouse.id()).status());
      assertEquals(CancelType.VIOLATION, app.reservations().get(r.id()).cancelType());

      // 超时释放：48 小时后两条待确认的预约都被释放，商品恢复为已发布
      Item book = find(app, "高等数学");
      app.reservations().reserve(chen, book.id(), book.version(), null);
      clock.advance(Duration.ofHours(48));
      assertEquals(2, app.reservations().releaseExpired());
      assertEquals(ItemStatus.PUBLISHED, app.items().get(book.id()).status());

      // 统计：成交数据不变，进行中的预约只剩已确认的耳机
      PlatformStats after = app.stats().platformStats(admin, null, null, null, null);
      assertEquals(before.completedCount(), after.completedCount());
      assertEquals(1, after.activeReservations());
      assertEquals(new BigDecimal("60.00"), app.stats().userStats(zhou).soldAmount());
      assertEquals(2, app.logs().query(admin, new LogQuery(null, null, LogService.SYSTEM,
          LogType.EXPIRE, null)).size());
    }
  }

  private static Item find(AppContext app, String keyword) {
    return app.items().search(new ItemQuery(keyword, null, null, null, null, null, 1,
        ItemQuery.DEFAULT_SIZE)).rows().get(0);
  }
}
