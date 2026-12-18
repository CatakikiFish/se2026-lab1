package com.campusmarket.service;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.CancelType;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemStatus;
import com.campusmarket.model.LogType;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.ReservationStatus;
import com.campusmarket.model.User;
import com.campusmarket.repository.Database;
import com.campusmarket.repository.ItemRepository;
import com.campusmarket.repository.RequestRepository;
import com.campusmarket.repository.ReservationRepository;
import com.campusmarket.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 预约交易服务（REQ-006 ~ REQ-009）。
 *
 * <p>每个方法都在一个事务中同时修改预约记录、商品状态并写日志。商品状态的修改都带
 * “原状态”条件，预约表上还有“同一商品只能有一条有效预约”的唯一索引，两道保险共同
 * 保证并发预约时只有一个人成功。
 */
public class ReservationService {

  /** 卖家确认预约的期限。 */
  public static final Duration CONFIRM_WINDOW = Duration.ofHours(48);

  private static final String TARGET = "RESERVATION";
  private static final String TAKEN = "该商品已被他人预约";

  private final Database db;
  private final ItemRepository items;
  private final ReservationRepository reservations;
  private final UserRepository users;
  private final LogService logs;
  private final IdempotencyGuard idempotency;
  private final Clock clock;

  /** 创建预约服务。 */
  public ReservationService(Database db, ItemRepository items, ReservationRepository reservations,
      UserRepository users, RequestRepository requests, LogService logs, Clock clock) {
    this.db = db;
    this.items = items;
    this.reservations = reservations;
    this.users = users;
    this.logs = logs;
    this.idempotency = new IdempotencyGuard(requests, clock);
    this.clock = clock;
  }

  /**
   * 买家预约商品。
   *
   * @param expectedVersion 买家页面上看到的商品版本号，用于识别旧页面
   * @param requestId 请求编号，网络重发时直接返回第一次的结果
   * @return 新建（或第一次创建）的预约
   */
  public Reservation reserve(User buyer, long itemId, int expectedVersion, String requestId) {
    Guards.requireTrader(buyer);
    return db.inTransaction(() -> {
      long id = idempotency.once(requestId, buyer.id(), "RESERVE",
          () -> doReserve(buyer, itemId, expectedVersion));
      return get(id);
    });
  }

  private long doReserve(User buyer, long itemId, int expectedVersion) {
    Item item = items.findById(itemId)
        .orElseThrow(() -> BusinessException.notFound("商品不存在或已被删除"));
    if (item.sellerId() == buyer.id()) {
      throw BusinessException.forbidden("不能预约本人发布的商品");
    }
    if (item.status() == ItemStatus.RESERVED || item.status() == ItemStatus.CONFIRMED) {
      throw BusinessException.conflict(TAKEN);
    }
    if (item.version() != expectedVersion) {
      throw Guards.staleItem();
    }
    if (item.status() != ItemStatus.PUBLISHED) {
      throw BusinessException.conflict("商品当前状态为“" + item.status().label() + "”，不能预约");
    }
    LocalDateTime now = now();
    if (!items.transit(itemId, ItemStatus.PUBLISHED, ItemStatus.RESERVED, expectedVersion, now)) {
      throw BusinessException.conflict(TAKEN);
    }
    long id;
    try {
      id = reservations.insertWaiting(itemId, buyer.id(), item.sellerId(), item.price(), now,
          now.plus(CONFIRM_WINDOW));
    } catch (Database.UniqueViolationException e) {
      throw BusinessException.conflict(TAKEN);
    }
    logs.record(buyer, LogType.RESERVE, TARGET, id, itemId, ItemStatus.PUBLISHED.label(),
        ItemStatus.RESERVED.label(), "锁定价格 " + item.price().toPlainString() + " 元");
    return id;
  }

  /**
   * 卖家确认预约。超过 48 小时的预约会先被释放，再提示卖家刷新。
   *
   * @return 确认后的预约
   */
  public Reservation confirm(User seller, long reservationId) {
    Guards.requireTrader(seller);
    // 超时释放单独提交，不能因为随后抛出的提示异常而被回滚
    boolean expired = db.inTransaction(() -> {
      Reservation r = get(reservationId);
      requireSeller(seller, r);
      if (r.isExpiredAt(now())) {
        expire(r);
        return true;
      }
      return false;
    });
    if (expired) {
      throw BusinessException.stale("该预约已超过 48 小时未确认，系统已自动取消，请刷新页面");
    }
    return db.inTransaction(() -> {
      Reservation r = get(reservationId);
      if (r.status() == ReservationStatus.WAITING) {
        LocalDateTime now = now();
        if (reservations.markConfirmed(reservationId, now)
            && items.transit(r.itemId(), ItemStatus.RESERVED, ItemStatus.CONFIRMED, null, now)) {
          logs.record(seller, LogType.CONFIRM, TARGET, reservationId, r.itemId(),
              ItemStatus.RESERVED.label(), ItemStatus.CONFIRMED.label(), null);
          return get(reservationId);
        }
      }
      throw BusinessException.stale("该预约已取消或已超时失效，请刷新页面");
    });
  }

  /**
   * 卖家拒绝预约，必须填写理由。
   *
   * @return 取消后的预约
   */
  public Reservation reject(User seller, long reservationId, String reason) {
    Guards.requireTrader(seller);
    String text = Guards.limit(Guards.requireText(reason, "拒绝预约时必须填写理由"), 200, "理由");
    return db.inTransaction(() -> {
      Reservation r = get(reservationId);
      requireSeller(seller, r);
      if (r.status() == ReservationStatus.CONFIRMED) {
        throw BusinessException.conflict("预约已确认，如需取消请使用“终止交易”");
      }
      cancelActive(seller, r, ReservationStatus.WAITING, ItemStatus.RESERVED,
          CancelType.SELLER_REJECT, LogType.REJECT, text);
      return get(reservationId);
    });
  }

  /**
   * 买家在卖家确认前取消预约。
   *
   * @return 取消后的预约
   */
  public Reservation cancel(User buyer, long reservationId) {
    Guards.requireTrader(buyer);
    return db.inTransaction(() -> {
      Reservation r = get(reservationId);
      requireBuyer(buyer, r);
      if (r.status() == ReservationStatus.CONFIRMED) {
        throw BusinessException.conflict("卖家已确认预约，请线下协商后由卖家操作终止交易");
      }
      cancelActive(buyer, r, ReservationStatus.WAITING, ItemStatus.RESERVED,
          CancelType.BUYER_CANCEL, LogType.CANCEL, "买家主动取消");
      return get(reservationId);
    });
  }

  /**
   * 卖家终止已确认的交易，必须填写原因。
   *
   * @return 取消后的预约
   */
  public Reservation terminate(User seller, long reservationId, String reason) {
    Guards.requireTrader(seller);
    String text = Guards.limit(Guards.requireText(reason, "终止交易时必须填写原因"), 200, "原因");
    return db.inTransaction(() -> {
      Reservation r = get(reservationId);
      requireSeller(seller, r);
      if (r.status() == ReservationStatus.WAITING) {
        throw BusinessException.conflict("预约尚未确认，请使用“拒绝预约”");
      }
      cancelActive(seller, r, ReservationStatus.CONFIRMED, ItemStatus.CONFIRMED,
          CancelType.SELLER_TERMINATE, LogType.TERMINATE, text);
      return get(reservationId);
    });
  }

  /**
   * 买家确认交易完成。重复点击时直接返回已完成的结果（幂等）。
   *
   * @return 完成后的预约
   */
  public Reservation complete(User buyer, long reservationId) {
    Guards.requireTrader(buyer);
    return db.inTransaction(() -> {
      Reservation r = get(reservationId);
      if (r.buyerId() != buyer.id()) {
        throw BusinessException.forbidden("只有本单预约的买家可以确认交易完成");
      }
      switch (r.status()) {
        case COMPLETED -> {
          return r;
        }
        case WAITING -> throw BusinessException.conflict("卖家尚未确认预约，暂不能确认完成");
        case CANCELLED -> throw BusinessException.stale("该预约已被取消或终止，请刷新页面");
        default -> {
          // CONFIRMED，继续执行
        }
      }
      LocalDateTime now = now();
      if (!reservations.markCompleted(reservationId, now)
          || !items.transit(r.itemId(), ItemStatus.CONFIRMED, ItemStatus.COMPLETED, null, now)) {
        throw BusinessException.stale("预约状态已变更，请刷新页面后重试");
      }
      logs.record(buyer, LogType.COMPLETE, TARGET, reservationId, r.itemId(),
          ItemStatus.CONFIRMED.label(), ItemStatus.COMPLETED.label(),
          "成交金额 " + r.price().toPlainString() + " 元");
      return get(reservationId);
    });
  }

  /**
   * 释放所有超过 48 小时未确认的预约，由定时任务调用。
   *
   * @return 释放的条数
   */
  public int releaseExpired() {
    return db.inTransaction(() -> {
      List<Reservation> expired = reservations.findExpired(now());
      expired.forEach(this::expire);
      return expired.size();
    });
  }

  /**
   * 违规下架时终止商品上的有效预约，必须在举报处理的事务中调用。
   *
   * @return 被终止的预约，没有时为空
   */
  public Optional<Reservation> cancelForViolation(User admin, long itemId, String reason) {
    Guards.requireAdmin(admin);
    return db.inTransaction(() -> {
      Optional<Reservation> active = reservations.findActiveByItem(itemId);
      active.ifPresent(r -> {
        if (!reservations.markCancelled(r.id(), r.status(), CancelType.VIOLATION, reason, now())) {
          throw BusinessException.stale("预约状态已变更，请刷新页面后重试");
        }
        logs.record(admin, LogType.CANCEL, TARGET, r.id(), itemId, r.status().label(),
            ReservationStatus.CANCELLED.label(), "因商品违规下架终止：" + reason);
      });
      return active;
    });
  }

  /**
   * 查看交易对方的联系方式：只有卖家确认后、本单的买卖双方才能看到。
   *
   * @return 对方的联系方式
   */
  public String counterpartContact(User actor, long reservationId) {
    Guards.requireTrader(actor);
    Reservation r = get(reservationId);
    boolean isBuyer = r.buyerId() == actor.id();
    if (!isBuyer && r.sellerId() != actor.id()) {
      throw BusinessException.forbidden("只有本次交易的买卖双方可以查看联系方式");
    }
    if (r.status() != ReservationStatus.CONFIRMED && r.status() != ReservationStatus.COMPLETED) {
      throw BusinessException.forbidden("卖家确认预约后才能查看对方联系方式");
    }
    long other = isBuyer ? r.sellerId() : r.buyerId();
    return users.findById(other).map(User::contact).orElse("");
  }

  /** 当前用户作为买家发起的预约。 */
  public List<Reservation> listAsBuyer(User actor) {
    Guards.requireTrader(actor);
    return reservations.findByBuyer(actor.id());
  }

  /** 当前用户作为卖家收到的预约。 */
  public List<Reservation> listAsSeller(User actor) {
    Guards.requireTrader(actor);
    return reservations.findBySeller(actor.id());
  }

  /**
   * 按编号获取预约。
   *
   * @throws BusinessException 不存在时
   */
  public Reservation get(long reservationId) {
    return reservations.findById(reservationId)
        .orElseThrow(() -> BusinessException.notFound("预约记录不存在"));
  }

  private void cancelActive(User actor, Reservation r, ReservationStatus from, ItemStatus itemFrom,
      CancelType type, LogType logType, String reason) {
    if (r.status() != from) {
      throw BusinessException.stale("预约状态已变更，请刷新页面后重试");
    }
    LocalDateTime now = now();
    if (!reservations.markCancelled(r.id(), from, type, reason, now)
        || !items.transit(r.itemId(), itemFrom, ItemStatus.PUBLISHED, null, now)) {
      throw BusinessException.stale("预约状态已变更，请刷新页面后重试");
    }
    logs.record(actor, logType, TARGET, r.id(), r.itemId(), itemFrom.label(),
        ItemStatus.PUBLISHED.label(), reason);
  }

  private void expire(Reservation r) {
    LocalDateTime now = now();
    String reason = "卖家超过 " + CONFIRM_WINDOW.toHours() + " 小时未确认";
    if (reservations.markCancelled(r.id(), ReservationStatus.WAITING, CancelType.TIMEOUT, reason,
        now)) {
      items.transit(r.itemId(), ItemStatus.RESERVED, ItemStatus.PUBLISHED, null, now);
      logs.record(null, LogType.EXPIRE, TARGET, r.id(), r.itemId(), ItemStatus.RESERVED.label(),
          ItemStatus.PUBLISHED.label(), reason);
    }
  }

  private static void requireSeller(User seller, Reservation r) {
    if (r.sellerId() != seller.id()) {
      throw BusinessException.forbidden("只能处理本人商品收到的预约");
    }
  }

  private static void requireBuyer(User buyer, Reservation r) {
    if (r.buyerId() != buyer.id()) {
      throw BusinessException.forbidden("只能取消本人发起的预约");
    }
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }
}
