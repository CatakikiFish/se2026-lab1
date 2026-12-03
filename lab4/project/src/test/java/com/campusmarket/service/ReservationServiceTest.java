package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.TestSupport;
import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.CancelType;
import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.ReservationStatus;
import com.campusmarket.model.User;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * REQ-006 ~ REQ-009、REQ-014：预约、确认、取消、终止、完成、超时与并发。
 */
class ReservationServiceTest extends TestSupport {

  @Test
  void reserveLocksPriceAndMarksItemReserved() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    assertEquals(ReservationStatus.WAITING, r.status());
    assertEquals(new BigDecimal("95.00"), r.price());
    assertEquals(r.createTime().plusHours(48), r.expireTime());
    assertEquals(ItemStatus.RESERVED, app.items().get(item.id()).status());
  }

  @Test
  void cannotReserveOwnItemOrAsAdmin() {
    Item item = publishedItem();
    BusinessException e = assertBusiness(ErrorCode.FORBIDDEN,
        () -> app.reservations().reserve(seller, item.id(), item.version(), null));
    assertEquals("不能预约本人发布的商品", e.getMessage());
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> app.reservations().reserve(admin, item.id(), item.version(), null));
  }

  @Test
  void secondBuyerIsToldItemIsTaken() {
    Item item = publishedItem();
    app.reservations().reserve(buyer, item.id(), item.version(), null);
    BusinessException e = assertBusiness(ErrorCode.CONFLICT,
        () -> app.reservations().reserve(other, item.id(), item.version(), null));
    assertEquals("该商品已被他人预约", e.getMessage());
  }

  @Test
  void resendWithSameRequestIdReturnsOriginalResult() {
    Item item = publishedItem();
    Reservation first = app.reservations().reserve(buyer, item.id(), item.version(), "rq-1");
    Reservation again = app.reservations().reserve(buyer, item.id(), item.version(), "rq-1");
    assertEquals(first.id(), again.id());
    assertEquals(1, app.reservations().listAsBuyer(buyer).size());
  }

  @Test
  void stalePageOnOffShelfOrCompletedItemIsBlocked() {
    Item item = publishedItem();
    int seen = item.version();
    app.items().offShelf(seller, item.id(), item.version());
    BusinessException e = assertBusiness(ErrorCode.STALE_STATE,
        () -> app.reservations().reserve(buyer, item.id(), seen, null));
    assertEquals("商品状态已更新，请刷新页面后重试", e.getMessage());
  }

  @Test
  void stalePageAfterPriceChangeIsBlocked() {
    Item item = publishedItem();
    Item edited = app.items().update(seller, item.id(), form("改价", Category.DIGITAL, "200"),
        item.version(), false);
    Item republished = app.items().review(admin, item.id(), true, "", edited.version());
    assertBusiness(ErrorCode.STALE_STATE,
        () -> app.reservations().reserve(buyer, item.id(), item.version(), null));
    Reservation r = app.reservations().reserve(buyer, item.id(), republished.version(), null);
    assertEquals(new BigDecimal("200.00"), r.price());
  }

  @Test
  void twentyConcurrentBuyersOnlyOneSucceeds() throws Exception {
    Item item = publishedItem();
    List<User> buyers = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      buyers.add(app.auth().register(String.format("2518410%02d", i), "买家" + i, PASSWORD,
          "微信 b" + i));
    }
    ExecutorService pool = Executors.newFixedThreadPool(20);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<String>> results = new ArrayList<>();
    for (User b : buyers) {
      results.add(pool.submit(() -> {
        start.await();
        long begin = System.nanoTime();
        try {
          app.reservations().reserve(b, item.id(), item.version(), null);
          return "OK";
        } catch (BusinessException e) {
          return e.getMessage();
        } finally {
          assertTrue(Duration.ofNanos(System.nanoTime() - begin).toMillis() < 2000);
        }
      }));
    }
    start.countDown();
    int success = 0;
    int taken = 0;
    for (Future<String> f : results) {
      String result = f.get(10, TimeUnit.SECONDS);
      if ("OK".equals(result)) {
        success++;
      } else if ("该商品已被他人预约".equals(result)) {
        taken++;
      }
    }
    pool.shutdown();
    assertEquals(1, success);
    assertEquals(19, taken);
    assertEquals(ItemStatus.RESERVED, app.items().get(item.id()).status());
    assertEquals(1, app.db().queryLong("SELECT COUNT(*) FROM reservations WHERE item_id = ?"
        + " AND status IN ('WAITING', 'CONFIRMED')", item.id()));
  }

  @Test
  void sellerConfirmsAndContactsBecomeVisible() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> app.reservations().counterpartContact(buyer, r.id()));
    Reservation confirmed = app.reservations().confirm(seller, r.id());
    assertEquals(ReservationStatus.CONFIRMED, confirmed.status());
    assertEquals(ItemStatus.CONFIRMED, app.items().get(item.id()).status());
    assertEquals("微信 lin", app.reservations().counterpartContact(buyer, r.id()));
    assertEquals("微信 wang", app.reservations().counterpartContact(seller, r.id()));
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> app.reservations().counterpartContact(other, r.id()));
  }

  @Test
  void onlySellerCanConfirmOrReject() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reservations().confirm(buyer, r.id()));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reservations().reject(other, r.id(), "x"));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reservations().cancel(other, r.id()));
  }

  @Test
  void sellerRejectWithReasonRestoresItem() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    assertBusiness(ErrorCode.VALIDATION, () -> app.reservations().reject(seller, r.id(), ""));
    Reservation rejected = app.reservations().reject(seller, r.id(), "已经线下卖掉了");
    assertEquals(ReservationStatus.CANCELLED, rejected.status());
    assertEquals(CancelType.SELLER_REJECT, rejected.cancelType());
    assertEquals("已经线下卖掉了", rejected.reason());
    Item restored = app.items().get(item.id());
    assertEquals(ItemStatus.PUBLISHED, restored.status());
    app.reservations().reserve(other, item.id(), restored.version(), null);
  }

  @Test
  void buyerCancelsBeforeConfirmButNotAfter() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    Reservation cancelled = app.reservations().cancel(buyer, r.id());
    assertEquals(CancelType.BUYER_CANCEL, cancelled.cancelType());
    assertBusiness(ErrorCode.STALE_STATE, () -> app.reservations().cancel(buyer, r.id()));

    Item again = app.items().get(item.id());
    Reservation r2 = app.reservations().reserve(buyer, item.id(), again.version(), null);
    app.reservations().confirm(seller, r2.id());
    BusinessException e = assertBusiness(ErrorCode.CONFLICT,
        () -> app.reservations().cancel(buyer, r2.id()));
    assertEquals("卖家已确认预约，请线下协商后由卖家操作终止交易", e.getMessage());
  }

  @Test
  void sellerTerminatesConfirmedTradeWithReason() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    assertBusiness(ErrorCode.CONFLICT, () -> app.reservations().terminate(seller, r.id(), "x"));
    app.reservations().confirm(seller, r.id());
    assertBusiness(ErrorCode.CONFLICT, () -> app.reservations().reject(seller, r.id(), "x"));
    assertBusiness(ErrorCode.VALIDATION, () -> app.reservations().terminate(seller, r.id(), " "));
    Reservation ended = app.reservations().terminate(seller, r.id(), "验货发现屏幕有坏点");
    assertEquals(CancelType.SELLER_TERMINATE, ended.cancelType());
    assertEquals(ItemStatus.PUBLISHED, app.items().get(item.id()).status());
  }

  @Test
  void buyerCompletesTradeIdempotently() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    assertBusiness(ErrorCode.CONFLICT, () -> app.reservations().complete(buyer, r.id()));
    app.reservations().confirm(seller, r.id());
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reservations().complete(other, r.id()));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reservations().complete(seller, r.id()));
    Reservation done = app.reservations().complete(buyer, r.id());
    assertEquals(ReservationStatus.COMPLETED, done.status());
    Reservation again = app.reservations().complete(buyer, r.id());
    assertEquals(done.finishTime(), again.finishTime());
    Item finished = app.items().get(item.id());
    assertEquals(ItemStatus.COMPLETED, finished.status());
    assertBusiness(ErrorCode.CONFLICT,
        () -> app.reservations().reserve(other, item.id(), finished.version(), null));
  }

  @Test
  void cancelledReservationCannotBeCompleted() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    app.reservations().confirm(seller, r.id());
    app.reservations().terminate(seller, r.id(), "未谈妥");
    assertBusiness(ErrorCode.STALE_STATE, () -> app.reservations().complete(buyer, r.id()));
  }

  @Test
  void reservationsExpireAfter48Hours() {
    Item item = publishedItem();
    final Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    clock.advance(Duration.ofHours(47));
    assertEquals(0, app.reservations().releaseExpired());
    clock.advance(Duration.ofHours(1));
    assertEquals(1, app.reservations().releaseExpired());
    Reservation expired = app.reservations().get(r.id());
    assertEquals(ReservationStatus.CANCELLED, expired.status());
    assertEquals(CancelType.TIMEOUT, expired.cancelType());
    assertEquals(ItemStatus.PUBLISHED, app.items().get(item.id()).status());
    assertEquals(0, app.reservations().releaseExpired());
  }

  @Test
  void confirmOnStalePageAfterTimeoutIsBlockedAndReleasePersists() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    clock.advance(Duration.ofHours(49));
    BusinessException e = assertBusiness(ErrorCode.STALE_STATE,
        () -> app.reservations().confirm(seller, r.id()));
    assertTrue(e.getMessage().contains("48 小时"));
    assertEquals(ReservationStatus.CANCELLED, app.reservations().get(r.id()).status());
    assertEquals(ItemStatus.PUBLISHED, app.items().get(item.id()).status());
  }

  @Test
  void confirmAfterBuyerCancelledIsBlocked() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    app.reservations().cancel(buyer, r.id());
    BusinessException e = assertBusiness(ErrorCode.STALE_STATE,
        () -> app.reservations().confirm(seller, r.id()));
    assertEquals("该预约已取消或已超时失效，请刷新页面", e.getMessage());
  }

  @Test
  void schedulerTickReleasesExpiredReservations() {
    Item item = publishedItem();
    app.reservations().reserve(buyer, item.id(), item.version(), null);
    clock.advance(Duration.ofHours(50));
    int[] released = {0};
    try (ExpiryScheduler scheduler = new ExpiryScheduler(app.reservations(), Duration.ofHours(1),
        n -> released[0] += n)) {
      scheduler.tick();
    }
    assertEquals(1, released[0]);
  }

  @Test
  void listsForBuyerAndSeller() {
    Item a = publishedItem("A", Category.BOOKS, "10");
    Item b = publishedItem("B", Category.BOOKS, "20");
    app.reservations().reserve(buyer, a.id(), a.version(), null);
    app.reservations().reserve(other, b.id(), b.version(), null);
    assertEquals(2, app.reservations().listAsSeller(seller).size());
    assertEquals(1, app.reservations().listAsBuyer(buyer).size());
    assertEquals("A", app.reservations().listAsBuyer(buyer).get(0).itemTitle());
    assertBusiness(ErrorCode.NOT_FOUND, () -> app.reservations().get(9999));
  }
}
