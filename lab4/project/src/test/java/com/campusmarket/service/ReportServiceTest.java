package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.TestSupport;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.CancelType;
import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.Report;
import com.campusmarket.model.ReportStatus;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.ReservationStatus;
import org.junit.jupiter.api.Test;

/**
 * REQ-010：举报与违规下架。
 */
class ReportServiceTest extends TestSupport {

  @Test
  void buyerSubmitsReportOnlyOncePerItem() {
    Item item = publishedItem();
    Report report = app.reports().submit(buyer, item.id(), "虚假信息", "图片与实物不符");
    assertEquals(ReportStatus.PENDING, report.status());
    assertEquals(1, app.reports().listPending(admin).size());
    assertBusiness(ErrorCode.CONFLICT,
        () -> app.reports().submit(buyer, item.id(), "价格欺诈", ""));
    app.reports().submit(other, item.id(), "价格欺诈", "");
    assertEquals(2, app.reports().listPending(admin).size());
  }

  @Test
  void reportValidation() {
    Item item = publishedItem();
    assertBusiness(ErrorCode.VALIDATION, () -> app.reports().submit(buyer, item.id(), null, ""));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reports().submit(seller, item.id(), "其他",
        ""));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reports().submit(admin, item.id(), "其他",
        ""));
    Item draft = app.items().saveDraft(seller, form("草稿", Category.BOOKS, "1"), null);
    assertBusiness(ErrorCode.STALE_STATE, () -> app.reports().submit(buyer, draft.id(), "其他",
        ""));
    assertBusiness(ErrorCode.NOT_FOUND, () -> app.reports().submit(buyer, 9999, "其他", ""));
  }

  @Test
  void acceptingReportOnReservedItemCancelsReservation() {
    Item item = publishedItem();
    final Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    Report report = app.reports().submit(other, item.id(), "违禁物品", "");
    Report handled = app.reports().handle(admin, report.id(), true, "确认违禁");
    assertEquals(ReportStatus.ACCEPTED, handled.status());
    assertEquals(ItemStatus.OFF_SHELF, app.items().get(item.id()).status());
    assertTrue(app.items().get(item.id()).offReason().contains("确认违禁"));
    Reservation cancelled = app.reservations().get(r.id());
    assertEquals(ReservationStatus.CANCELLED, cancelled.status());
    assertEquals(CancelType.VIOLATION, cancelled.cancelType());
  }

  @Test
  void acceptingReportOnConfirmedItemCancelsReservation() {
    Item item = publishedItem();
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    app.reservations().confirm(seller, r.id());
    Report report = app.reports().submit(other, item.id(), "虚假信息", "");
    app.reports().handle(admin, report.id(), true, "信息虚假");
    assertEquals(ItemStatus.OFF_SHELF, app.items().get(item.id()).status());
    assertEquals(ReservationStatus.CANCELLED, app.reservations().get(r.id()).status());
  }

  @Test
  void acceptingClosesAllPendingReportsOnSameItem() {
    Item item = publishedItem();
    Report first = app.reports().submit(buyer, item.id(), "虚假信息", "");
    Report second = app.reports().submit(other, item.id(), "价格欺诈", "");
    app.reports().handle(admin, first.id(), true, "属实");
    assertEquals(ReportStatus.ACCEPTED, app.reports().get(second.id()).status());
    assertTrue(app.reports().listPending(admin).isEmpty());
    assertEquals(2, app.reports().listAll(admin).size());
  }

  @Test
  void dismissKeepsItemOnSale() {
    Item item = publishedItem();
    Report report = app.reports().submit(buyer, item.id(), "其他", "");
    Report dismissed = app.reports().handle(admin, report.id(), false, "经核实信息无误");
    assertEquals(ReportStatus.DISMISSED, dismissed.status());
    assertEquals(ItemStatus.PUBLISHED, app.items().get(item.id()).status());
    assertBusiness(ErrorCode.STALE_STATE,
        () -> app.reports().handle(admin, report.id(), true, "再次处理"));
  }

  @Test
  void cannotForceOffShelfFinishedItem() {
    Item item = publishedItem();
    Report report = app.reports().submit(other, item.id(), "其他", "");
    Reservation r = app.reservations().reserve(buyer, item.id(), item.version(), null);
    app.reservations().confirm(seller, r.id());
    app.reservations().complete(buyer, r.id());
    assertTrue(assertBusiness(ErrorCode.CONFLICT,
        () -> app.reports().handle(admin, report.id(), true, "属实")).getMessage()
        .contains("交易已结束"));
  }

  @Test
  void handlingRequiresAdminAndOpinion() {
    Item item = publishedItem();
    Report report = app.reports().submit(buyer, item.id(), "其他", "");
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reports().handle(buyer, report.id(), true,
        "x"));
    assertBusiness(ErrorCode.VALIDATION, () -> app.reports().handle(admin, report.id(), true,
        ""));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.reports().listAll(seller));
  }
}
