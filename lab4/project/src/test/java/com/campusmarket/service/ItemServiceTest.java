package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.TestSupport;
import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.ItemQuery;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.PageResult;
import com.campusmarket.model.Reservation;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * REQ-002 ~ REQ-005：发布、审核、修改下架、查询。
 */
class ItemServiceTest extends TestSupport {

  @Test
  void saveDraftAndSubmitForReview() {
    Item draft = app.items().saveDraft(seller, form("高数教材", Category.BOOKS, "35"), null);
    assertEquals(ItemStatus.DRAFT, draft.status());
    Item pending = app.items().submitDraft(seller, draft.id(), draft.version());
    assertEquals(ItemStatus.PENDING, pending.status());
  }

  @Test
  void publishDirectlyGoesToPending() {
    Item item = app.items().publish(seller, form("篮球", Category.SPORTS, "45.50"), null);
    assertEquals(ItemStatus.PENDING, item.status());
    assertEquals(new BigDecimal("45.50"), item.price());
  }

  @ParameterizedTest
  @ValueSource(strings = {"-10", "0", "abc", "19.999", "100000", ""})
  void illegalPriceIsRejectedForDraftAndPublish(String price) {
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().saveDraft(seller, form("测试", Category.BOOKS, price), null));
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().publish(seller, form("测试", Category.BOOKS, price), null));
  }

  @Test
  void requiredFieldsAreChecked() {
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().publish(seller, form(" ", Category.BOOKS, "10"), null));
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().publish(seller, form("标题", null, "10"), null));
    assertBusiness(ErrorCode.VALIDATION, () -> app.items().publish(seller, null, null));
    String longTitle = "很".repeat(41);
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().publish(seller, form(longTitle, Category.BOOKS, "10"), null));
    ItemForm tooManyImages = new ItemForm("标题", Category.BOOKS, "10", "", "",
        List.of("1", "2", "3", "4", "5", "6", "7"));
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().publish(seller, tooManyImages, null));
  }

  @Test
  void sameRequestIdCreatesOnlyOneItem() {
    ItemForm form = form("重复点击测试", Category.DIGITAL, "10");
    Item first = app.items().publish(seller, form, "req-1");
    Item second = app.items().publish(seller, form, "req-1");
    assertEquals(first.id(), second.id());
    assertEquals(1, app.items().listMine(seller).size());
    app.items().publish(seller, form, "req-2");
    assertEquals(2, app.items().listMine(seller).size());
  }

  @Test
  void adminReviewPassAndReject() {
    Item a = app.items().publish(seller, form("A", Category.BOOKS, "10"), null);
    Item b = app.items().publish(seller, form("B", Category.BOOKS, "10"), null);
    assertEquals(2, app.items().listPending(admin).size());
    assertEquals(ItemStatus.PUBLISHED,
        app.items().review(admin, a.id(), true, "", a.version()).status());
    assertBusiness(ErrorCode.VALIDATION,
        () -> app.items().review(admin, b.id(), false, " ", b.version()));
    Item rejected = app.items().review(admin, b.id(), false, "图片不清晰", b.version());
    assertEquals(ItemStatus.DRAFT, rejected.status());
    assertEquals("图片不清晰", rejected.rejectReason());
  }

  @Test
  void secondAdminWithStalePageIsBlocked() {
    Item item = app.items().publish(seller, form("A", Category.BOOKS, "10"), null);
    int seenByBoth = item.version();
    app.items().review(admin, item.id(), true, "", seenByBoth);
    BusinessException e = assertBusiness(ErrorCode.STALE_STATE,
        () -> app.items().review(admin, item.id(), false, "迟到的驳回", seenByBoth));
    assertEquals("商品状态已更新，请刷新页面后重试", e.getMessage());
  }

  @Test
  void ordinaryUserCannotReview() {
    Item item = app.items().publish(seller, form("A", Category.BOOKS, "10"), null);
    assertBusiness(ErrorCode.FORBIDDEN,
        () -> app.items().review(buyer, item.id(), true, "", item.version()));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.items().listPending(buyer));
  }

  @Test
  void editingDraftKeepsDraftUnlessSubmitted() {
    Item draft = app.items().saveDraft(seller, form("A", Category.BOOKS, "10"), null);
    Item edited = app.items().update(seller, draft.id(), form("A2", Category.BOOKS, "12"),
        draft.version(), false);
    assertEquals(ItemStatus.DRAFT, edited.status());
    assertEquals("A2", edited.title());
    Item submitted = app.items().update(seller, draft.id(), form("A3", Category.BOOKS, "12"),
        edited.version(), true);
    assertEquals(ItemStatus.PENDING, submitted.status());
  }

  @Test
  void editingPublishedItemRequiresNewReview() {
    Item item = publishedItem();
    Item edited = app.items().update(seller, item.id(), form("新标题", Category.DIGITAL, "80"),
        item.version(), false);
    assertEquals(ItemStatus.PENDING, edited.status());
    assertEquals(new BigDecimal("80.00"), edited.price());
  }

  @Test
  void onlyDraftAndPublishedCanBeEditedOrTakenDown() {
    Item reserved = publishedItem();
    app.reservations().reserve(buyer, reserved.id(), reserved.version(), null);
    Item reservedNow = app.items().get(reserved.id());
    assertTrue(assertBusiness(ErrorCode.CONFLICT, () -> app.items().update(seller,
        reservedNow.id(), form("改价", Category.DIGITAL, "1"), reservedNow.version(), false))
        .getMessage().contains("拒绝预约"));
    assertBusiness(ErrorCode.CONFLICT,
        () -> app.items().offShelf(seller, reservedNow.id(), reservedNow.version()));

    Item confirmedItem = publishedItem("耳机", Category.DIGITAL, "150");
    Reservation r = app.reservations().reserve(buyer, confirmedItem.id(),
        confirmedItem.version(), null);
    app.reservations().confirm(seller, r.id());
    Item confirmedNow = app.items().get(confirmedItem.id());
    assertTrue(assertBusiness(ErrorCode.CONFLICT, () -> app.items().offShelf(seller,
        confirmedNow.id(), confirmedNow.version())).getMessage().contains("终止交易"));

    app.reservations().complete(buyer, r.id());
    Item completed = app.items().get(confirmedItem.id());
    assertBusiness(ErrorCode.CONFLICT, () -> app.items().update(seller, completed.id(),
        form("x", Category.DIGITAL, "1"), completed.version(), false));

    Item pending = app.items().publish(seller, form("待审", Category.BOOKS, "5"), null);
    assertBusiness(ErrorCode.CONFLICT,
        () -> app.items().offShelf(seller, pending.id(), pending.version()));
  }

  @Test
  void stalePageCannotEditItemJustReserved() {
    Item item = publishedItem();
    int seenBySeller = item.version();
    app.reservations().reserve(buyer, item.id(), item.version(), null);
    BusinessException e = assertBusiness(ErrorCode.STALE_STATE, () -> app.items().update(seller,
        item.id(), form("改价", Category.DIGITAL, "1"), seenBySeller, false));
    assertEquals("商品状态已更新，请刷新页面后重试", e.getMessage());
  }

  @Test
  void sellerTakesDownOwnPublishedItem() {
    Item item = publishedItem();
    Item off = app.items().offShelf(seller, item.id(), item.version());
    assertEquals(ItemStatus.OFF_SHELF, off.status());
    assertEquals("卖家主动下架", off.offReason());
    assertBusiness(ErrorCode.CONFLICT, () -> app.items().offShelf(seller, off.id(),
        off.version()));
  }

  @Test
  void othersCannotModifySellerItems() {
    Item item = publishedItem();
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.items().offShelf(buyer, item.id(),
        item.version()));
    assertBusiness(ErrorCode.FORBIDDEN, () -> app.items().update(buyer, item.id(),
        form("x", Category.DIGITAL, "1"), item.version(), false));
    assertBusiness(ErrorCode.UNAUTHORIZED, () -> app.items().offShelf(null, item.id(), 0));
  }

  @Test
  void searchCombinesKeywordCategoryPriceAndStatus() {
    publishedItem("卡西欧计算器", Category.DIGITAL, "95");
    publishedItem("小米移动电源", Category.DIGITAL, "60");
    publishedItem("索尼耳机", Category.DIGITAL, "150");
    publishedItem("高等数学教材", Category.BOOKS, "35");
    Item reserved = publishedItem("计算器保护套", Category.DIGITAL, "20");
    app.reservations().reserve(buyer, reserved.id(), reserved.version(), null);
    app.items().saveDraft(seller, form("计算器草稿", Category.DIGITAL, "50"), null);

    assertEquals(4, search("", null, null, null, null).total());
    assertEquals(1, search("计算器", null, null, null, null).total());
    assertEquals(2, search("计算器", null, null, null,
        EnumSet.of(ItemStatus.PUBLISHED, ItemStatus.RESERVED)).total());
    assertEquals(3, search("", Category.DIGITAL, null, null, null).total());
    assertEquals(2, search("", Category.DIGITAL, "50", "100", null).total());
    assertEquals(1, search("", null, "150", "150", null).total());
    assertEquals(0, search("不存在的商品", null, null, null, null).total());
  }

  @Test
  void searchNeverReturnsDraftPendingOrOffShelf() {
    app.items().saveDraft(seller, form("草稿", Category.BOOKS, "1"), null);
    app.items().publish(seller, form("待审", Category.BOOKS, "1"), null);
    Item off = publishedItem("下架", Category.BOOKS, "1");
    app.items().offShelf(seller, off.id(), off.version());
    PageResult<com.campusmarket.model.Item> result = search("", null, null, null,
        EnumSet.allOf(ItemStatus.class));
    assertEquals(0, result.total());
  }

  @Test
  void illegalPriceRangeIsRejected() {
    BusinessException e = assertBusiness(ErrorCode.VALIDATION,
        () -> search("", null, "100", "50", null));
    assertTrue(e.getMessage().contains("价格区间输入不合法"));
    assertBusiness(ErrorCode.VALIDATION, () -> app.items().search(new ItemQuery("", null,
        new BigDecimal("-1"), null, null, null, 1, 8)));
  }

  @Test
  void keywordWildcardsAreTreatedLiterally() {
    publishedItem("100% 新的耳机", Category.DIGITAL, "10");
    publishedItem("普通耳机", Category.DIGITAL, "10");
    assertEquals(1, search("100%", null, null, null, null).total());
    assertEquals(0, search("_", null, null, null, null).total());
  }

  @Test
  void searchIsPagedAndSorted() {
    for (int i = 1; i <= 10; i++) {
      publishedItem("商品" + i, Category.DAILY, String.valueOf(i * 10));
    }
    ItemQuery query = new ItemQuery("", null, null, null, null, ItemQuery.Sort.PRICE_ASC, 2, 4);
    PageResult<Item> page = app.items().search(query);
    assertEquals(10, page.total());
    assertEquals(3, page.totalPages());
    assertEquals(4, page.rows().size());
    assertEquals(new BigDecimal("50.00"), page.rows().get(0).price());
    PageResult<Item> desc = app.items().search(new ItemQuery("", null, null, null, null,
        ItemQuery.Sort.PRICE_DESC, 1, 4));
    assertEquals(new BigDecimal("100.00"), desc.rows().get(0).price());
  }

  @Test
  void getUnknownItemIsNotFound() {
    assertBusiness(ErrorCode.NOT_FOUND, () -> app.items().get(9999));
  }

  @Test
  void reviewPassClearsPreviousRejectReason() {
    Item item = app.items().publish(seller, form("A", Category.BOOKS, "10"), null);
    Item rejected = app.items().review(admin, item.id(), false, "信息不全", item.version());
    Item resubmitted = app.items().submitDraft(seller, rejected.id(), rejected.version());
    Item passed = app.items().review(admin, item.id(), true, "", resubmitted.version());
    assertNull(passed.rejectReason());
  }

  private PageResult<Item> search(String keyword, Category category, String min, String max,
      EnumSet<ItemStatus> statuses) {
    return app.items().search(new ItemQuery(keyword, category,
        com.campusmarket.util.Money.parseBound(min), com.campusmarket.util.Money.parseBound(max),
        statuses, ItemQuery.Sort.NEWEST, 1, 20));
  }
}
