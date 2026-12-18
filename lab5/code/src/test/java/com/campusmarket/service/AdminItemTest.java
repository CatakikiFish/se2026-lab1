package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.TestSupport;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.LogQuery;
import com.campusmarket.model.LogType;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 实验五新增的管理员商品操作，对应 /v1/item 的新增、调价、删除和列表。
 */
class AdminItemTest extends TestSupport {

  private ItemForm platformForm(String price) {
    return new ItemForm("平台代售商品", Category.DAILY, price, "未注明", "接口录入", List.of());
  }

  @Test
  void adminListsItemDirectlyWithoutReview() {
    Item item = app.items().listByAdmin(admin, platformForm("9.90"));
    assertEquals(ItemStatus.PUBLISHED, item.status());
    assertEquals(admin.id(), item.sellerId());
    assertEquals(new BigDecimal("9.90"), item.price());
  }

  @Test
  void adminMayListFreeItemsButStudentsMayNot() {
    Item free = app.items().listByAdmin(admin, platformForm("0.00"));
    assertEquals(0, free.price().signum());
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().publish(seller, form("免费送", Category.BOOKS, "0"), null));
  }

  @Test
  void onlyAdminsUseTheAdminOperations() {
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.items().listByAdmin(seller, platformForm("1")));
    Item item = app.items().listByAdmin(admin, platformForm("1"));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.items().changePrice(buyer, item.id(), "2"));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.items().remove(buyer, item.id()));
  }

  @Test
  void changePriceKeepsOtherFields() {
    Item item = app.items().listByAdmin(admin, platformForm("9.90"));
    Item changed = app.items().changePrice(admin, item.id(), "12.00");
    assertEquals(new BigDecimal("12.00"), changed.price());
    assertEquals(item.title(), changed.title());
    assertEquals(item.category(), changed.category());
    assertEquals(item.sellerId(), changed.sellerId());
    assertEquals(item.status(), changed.status());
    assertEquals(item.version() + 1, changed.version());
  }

  @Test
  void removedItemsBehaveAsMissingAndIdsAreNotReused() {
    final Item first = app.items().listByAdmin(admin, platformForm("9.90"));
    Item second = app.items().listByAdmin(admin, platformForm("9.90"));
    app.items().remove(admin, second.id());
    assertBusiness(ErrorCode.NOT_FOUND, () -> app.items().get(second.id()));
    assertBusiness(ErrorCode.NOT_FOUND, () -> app.items().changePrice(admin, second.id(), "1"));
    assertBusiness(ErrorCode.NOT_FOUND, () -> app.items().remove(admin, second.id()));
    assertEquals(List.of(first.id()),
        app.items().listPresent(buyer).stream().map(Item::id).toList());
    Item third = app.items().listByAdmin(admin, platformForm("1"));
    assertTrue(third.id() > second.id());
    List<LogType> types = app.logs().query(admin, LogQuery.all()).stream()
        .map(log -> log.type()).toList();
    assertTrue(types.contains(LogType.ADMIN_LIST));
    assertTrue(types.contains(LogType.ADMIN_REMOVE));
  }

  @Test
  void itemsWithActiveReservationsCannotBeRemoved() {
    Item item = publishedItem();
    app.reservations().reserve(buyer, item.id(), item.version(), null);
    assertBusiness(ErrorCode.CONFLICT, () -> app.items().remove(admin, item.id()));
  }
}
