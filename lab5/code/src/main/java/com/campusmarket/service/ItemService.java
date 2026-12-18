package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.ItemQuery;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.LogType;
import com.campusmarket.model.PageResult;
import com.campusmarket.model.User;
import com.campusmarket.repository.Database;
import com.campusmarket.repository.ItemRepository;
import com.campusmarket.repository.RequestRepository;
import com.campusmarket.util.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 商品服务：发布、修改、下架、查询与审核（REQ-002 ~ REQ-005）。
 */
public class ItemService {

  /** 买家在市场中可以查看的商品状态。 */
  public static final Set<ItemStatus> PUBLIC_STATUSES = EnumSet.of(ItemStatus.PUBLISHED,
      ItemStatus.RESERVED, ItemStatus.CONFIRMED, ItemStatus.COMPLETED);

  /** 单个商品最多上传的图片数。 */
  public static final int MAX_IMAGES = 6;

  private static final String TARGET = "ITEM";

  private final Database db;
  private final ItemRepository items;
  private final LogService logs;
  private final IdempotencyGuard idempotency;
  private final Clock clock;

  /** 创建商品服务。 */
  public ItemService(Database db, ItemRepository items, RequestRepository requests,
      LogService logs, Clock clock) {
    this.db = db;
    this.items = items;
    this.logs = logs;
    this.idempotency = new IdempotencyGuard(requests, clock);
    this.clock = clock;
  }

  /**
   * 保存为草稿。
   *
   * @param requestId 请求编号，用于防止重复点击生成多份草稿
   * @return 草稿商品
   */
  public Item saveDraft(User actor, ItemForm form, String requestId) {
    return create(actor, form, requestId, ItemStatus.DRAFT);
  }

  /**
   * 填写完成后直接提交审核。
   *
   * @param requestId 请求编号，重复提交只会生成一份商品
   * @return 待审核商品
   */
  public Item publish(User actor, ItemForm form, String requestId) {
    return create(actor, form, requestId, ItemStatus.PENDING);
  }

  private Item create(User actor, ItemForm form, String requestId, ItemStatus status) {
    Guards.requireTrader(actor);
    ValidForm valid = validate(form);
    String action = status == ItemStatus.DRAFT ? "SAVE_DRAFT" : "PUBLISH";
    return db.inTransaction(() -> {
      long id = idempotency.once(requestId, actor.id(), action, () -> {
        long newId = items.insert(actor.id(), valid.title, form.category(), valid.price,
            valid.quality, valid.description, form.images(), status, now());
        LogType type = status == ItemStatus.DRAFT ? LogType.SAVE_DRAFT : LogType.SUBMIT_REVIEW;
        logs.record(actor, type, TARGET, newId, newId, null, status.label(), null);
        return newId;
      });
      return get(id);
    });
  }

  /**
   * 修改商品。草稿修改后仍为草稿（submit 为 true 时直接提审）；已发布商品修改后重新进入待审核。
   *
   * @param expectedVersion 页面上看到的版本号
   * @param submit 草稿修改后是否同时提交审核
   * @return 修改后的商品
   */
  public Item update(User actor, long itemId, ItemForm form, int expectedVersion,
      boolean submit) {
    Guards.requireTrader(actor);
    ValidForm valid = validate(form);
    return db.inTransaction(() -> {
      Item item = get(itemId);
      Guards.requireOwner(actor, item);
      checkEditable(item, expectedVersion, "修改");
      ItemStatus target = item.status() == ItemStatus.DRAFT && !submit
          ? ItemStatus.DRAFT : ItemStatus.PENDING;
      if (!items.updateContent(itemId, expectedVersion, valid.title, form.category(),
          valid.price, valid.quality, valid.description, form.images(), target, now())) {
        throw Guards.staleItem();
      }
      LogType type = target == ItemStatus.PENDING ? LogType.SUBMIT_REVIEW : LogType.UPDATE_ITEM;
      logs.record(actor, type, TARGET, itemId, itemId, item.status().label(), target.label(),
          item.status() == ItemStatus.PUBLISHED ? "已发布商品修改后需重新审核" : null);
      return get(itemId);
    });
  }

  /**
   * 草稿提交审核。
   *
   * @return 待审核商品
   */
  public Item submitDraft(User actor, long itemId, int expectedVersion) {
    Guards.requireTrader(actor);
    return db.inTransaction(() -> {
      Item item = get(itemId);
      Guards.requireOwner(actor, item);
      if (item.version() != expectedVersion || item.status() != ItemStatus.DRAFT) {
        throw Guards.staleItem();
      }
      validate(new ItemForm(item.title(), item.category(), item.price().toPlainString(),
          item.quality(), item.description(), item.images()));
      transit(item, ItemStatus.PENDING, expectedVersion);
      logs.record(actor, LogType.SUBMIT_REVIEW, TARGET, itemId, itemId, item.status().label(),
          ItemStatus.PENDING.label(), null);
      return get(itemId);
    });
  }

  /**
   * 卖家主动下架，仅草稿或已发布状态允许。
   *
   * @return 下架后的商品
   */
  public Item offShelf(User actor, long itemId, int expectedVersion) {
    Guards.requireTrader(actor);
    return db.inTransaction(() -> {
      Item item = get(itemId);
      Guards.requireOwner(actor, item);
      checkEditable(item, expectedVersion, "下架");
      transit(item, ItemStatus.OFF_SHELF, expectedVersion);
      items.setOffReason(itemId, "卖家主动下架");
      logs.record(actor, LogType.OFF_SHELF, TARGET, itemId, itemId, item.status().label(),
          ItemStatus.OFF_SHELF.label(), "卖家主动下架");
      return get(itemId);
    });
  }

  /**
   * 管理员审核。
   *
   * @param pass true 为审核通过，false 为驳回
   * @param reason 驳回理由，驳回时必填
   * @param expectedVersion 审核页面上看到的版本号
   * @return 审核后的商品
   */
  public Item review(User admin, long itemId, boolean pass, String reason, int expectedVersion) {
    Guards.requireAdmin(admin);
    String note = pass ? Guards.limit(reason, 200, "审核意见")
        : Guards.limit(Guards.requireText(reason, "驳回时必须填写驳回理由"), 200, "驳回理由");
    return db.inTransaction(() -> {
      Item item = get(itemId);
      if (item.status() != ItemStatus.PENDING || item.version() != expectedVersion) {
        throw Guards.staleItem();
      }
      ItemStatus target = pass ? ItemStatus.PUBLISHED : ItemStatus.DRAFT;
      transit(item, target, expectedVersion);
      items.setRejectReason(itemId, pass ? null : note);
      logs.record(admin, pass ? LogType.REVIEW_PASS : LogType.REVIEW_REJECT, TARGET, itemId,
          itemId, item.status().label(), target.label(), note.isEmpty() ? null : note);
      return get(itemId);
    });
  }

  /**
   * 商品组合查询（REQ-005）。只会返回买家可见状态的商品。
   *
   * @return 分页结果
   */
  public PageResult<Item> search(ItemQuery query) {
    BigDecimal min = query.minPrice();
    BigDecimal max = query.maxPrice();
    if (min != null && min.signum() < 0 || max != null && max.signum() < 0
        || min != null && max != null && min.compareTo(max) > 0) {
      throw BusinessException.validation("价格区间输入不合法：最低价不能大于最高价，且不能为负数");
    }
    Set<ItemStatus> statuses = EnumSet.copyOf(query.statuses());
    statuses.retainAll(PUBLIC_STATUSES);
    if (statuses.isEmpty()) {
      statuses.add(ItemStatus.PUBLISHED);
    }
    return items.search(new ItemQuery(query.keyword(), query.category(), min, max, statuses,
        query.sort(), query.page(), query.size()));
  }

  /**
   * 按编号获取商品。
   *
   * @throws BusinessException 商品不存在时
   */
  public Item get(long itemId) {
    return items.findById(itemId)
        .orElseThrow(() -> BusinessException.notFound("商品不存在或已被删除"));
  }

  /** 当前卖家发布的全部商品。 */
  public List<Item> listMine(User actor) {
    Guards.requireTrader(actor);
    return items.findBySeller(actor.id());
  }

  /** 待审核商品列表。 */
  public List<Item> listPending(User admin) {
    Guards.requireAdmin(admin);
    return items.findByStatus(ItemStatus.PENDING);
  }

  /**
   * 管理员直接上架一件平台代售商品（实验五 POST /v1/item）。管理员录入的商品不需要审核，
   * 卖家记为该管理员，价格允许为 0（免费赠送）。
   *
   * @param form 商品内容，HTTP 入口只收到价格，其余字段由入口补齐默认值
   * @return 已发布的商品
   */
  public Item listByAdmin(User admin, ItemForm form) {
    Guards.requireAdmin(admin);
    ValidForm valid = validate(form, true);
    return db.inTransaction(() -> {
      long id = items.insert(admin.id(), valid.title, form.category(), valid.price,
          valid.quality, valid.description, form.images(), ItemStatus.PUBLISHED, now());
      logs.record(admin, LogType.ADMIN_LIST, TARGET, id, id, null,
          ItemStatus.PUBLISHED.label(), "管理员录入，免审核");
      return get(id);
    });
  }

  /**
   * 管理员只调整价格（实验五 PATCH /v1/item），标题、分类、卖家和状态保持不变。
   *
   * @param priceText 新价格，单位元
   * @return 调价后的商品
   */
  public Item changePrice(User admin, long itemId, String priceText) {
    Guards.requireAdmin(admin);
    BigDecimal price = Money.parsePrice(priceText, true);
    return db.inTransaction(() -> {
      Item item = get(itemId);
      if (!items.updatePrice(itemId, item.version(), price, now())) {
        throw Guards.staleItem();
      }
      logs.record(admin, LogType.UPDATE_ITEM, TARGET, itemId, itemId, item.status().label(),
          item.status().label(),
          "管理员调价：" + Money.format(item.price()) + " 改为 " + Money.format(price));
      return get(itemId);
    });
  }

  /**
   * 管理员删除商品（实验五 DELETE /v1/item）。记录保留在数据库中供日志追溯，
   * 之后查询、修改或再次删除都按商品不存在处理。有进行中的预约时不能删除。
   */
  public void remove(User admin, long itemId) {
    Guards.requireAdmin(admin);
    db.run(() -> {
      Item item = get(itemId);
      if (item.status() == ItemStatus.RESERVED || item.status() == ItemStatus.CONFIRMED) {
        throw BusinessException.conflict("商品有进行中的预约，请先处理预约后再删除");
      }
      if (!items.markRemoved(itemId, "管理员删除", now())) {
        throw Guards.staleItem();
      }
      logs.record(admin, LogType.ADMIN_REMOVE, TARGET, itemId, itemId, item.status().label(),
          "已删除", null);
    });
  }

  /** 全部未删除的商品，任何登录用户都可以查看。 */
  public List<Item> listPresent(User actor) {
    Guards.requireLogin(actor);
    return items.findAllPresent();
  }

  private void checkEditable(Item item, int expectedVersion, String action) {
    if (item.version() != expectedVersion) {
      throw Guards.staleItem();
    }
    switch (item.status()) {
      case DRAFT, PUBLISHED -> {
        // 允许操作
      }
      case PENDING -> throw BusinessException.conflict("商品正在审核中，请等待审核结果后再" + action);
      case RESERVED -> throw BusinessException.conflict(
          "商品已被买家预约，不能直接" + action + "。请先在“收到的预约”中拒绝预约，使商品恢复为已发布");
      case CONFIRMED -> throw BusinessException.conflict(
          "交易已确认，不能单方面" + action + "。如需取消请先执行“终止交易”");
      case COMPLETED -> throw BusinessException.conflict("交易已完成的商品不能" + action);
      default -> throw BusinessException.conflict("商品已下架，不能" + action);
    }
  }

  private void transit(Item item, ItemStatus target, int expectedVersion) {
    if (!item.status().canTransitTo(target)
        || !items.transit(item.id(), item.status(), target, expectedVersion, now())) {
      throw Guards.staleItem();
    }
  }

  private ValidForm validate(ItemForm form) {
    return validate(form, false);
  }

  private ValidForm validate(ItemForm form, boolean allowFree) {
    if (form == null) {
      throw BusinessException.validation("请填写商品信息");
    }
    String title = Guards.limit(Guards.requireText(form.title(), "请填写商品标题"), 40, "标题");
    if (form.category() == null) {
      throw BusinessException.validation("请选择商品分类");
    }
    BigDecimal price = Money.parsePrice(form.priceText(), allowFree);
    String quality = Guards.limit(form.quality(), 20, "成色");
    String description = Guards.limit(form.description(), 500, "描述");
    if (form.images().size() > MAX_IMAGES) {
      throw BusinessException.validation("图片最多上传 " + MAX_IMAGES + " 张");
    }
    return new ValidForm(title, price, quality, description);
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }

  private record ValidForm(String title, BigDecimal price, String quality, String description) {
  }
}
