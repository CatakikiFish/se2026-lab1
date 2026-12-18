package com.campusmarket.api;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.Item;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.User;
import com.campusmarket.service.ItemService;
import com.campusmarket.service.ReservationService;
import com.campusmarket.util.Money;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 实验五自选的业务动作：买家预约商品（POST /v1/reservations），不属于课程公共约定。
 *
 * <p>直接复用桌面端“预约”按钮调用的 {@link ReservationService#reserve}：
 * 锁定价格、商品变为已预约、写操作日志都在同一个事务里完成。请求头 Idempotency-Key
 * 对应原有的请求编号，网络重发同一个请求只会生成一条预约。
 */
final class ReservationApi {

  private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

  private final ItemService items;
  private final ReservationService reservations;
  private final Access access;

  ReservationApi(ItemService items, ReservationService reservations, Access access) {
    this.items = items;
    this.reservations = reservations;
    this.access = access;
  }

  /** POST /v1/reservations：正文 {"itemId": "I7"}，成功返回 201 和新预约。 */
  ApiResponse create(ApiRequest request) {
    User buyer = access.caller(request);
    if (buyer.isAdmin()) {
      throw ApiException.forbidden("管理员不参与买卖，不能预约商品");
    }
    String key = request.header("Idempotency-Key");
    if (key != null && !IDEMPOTENCY_KEY.matcher(key).matches()) {
      throw ApiException.invalid("Idempotency-Key 须为 1~64 个字母、数字、下划线或连字符");
    }
    Map<String, Object> body = request.jsonObject();
    Rules.onlyFields(body, "itemId");
    Object rawId = body.get("itemId");
    if (!(rawId instanceof String text)) {
      throw ApiException.invalid("itemId 必须是字符串，例如 I7");
    }
    long itemId = ItemApi.parseItemId(text);
    try {
      Item item = items.get(itemId);
      // 请求编号按用户区分，不同买家使用相同的 Idempotency-Key 不会互相影响
      String requestId = key == null ? null : "api-" + buyer.id() + "-" + key;
      Reservation reservation = reservations.reserve(buyer, itemId, item.version(), requestId);
      return ApiResponse.of(201, view(reservation));
    } catch (BusinessException e) {
      if (e.code() == ErrorCode.CONFLICT || e.code() == ErrorCode.STALE_STATE) {
        throw ApiException.conflict("ITEM_UNAVAILABLE", e.getMessage());
      }
      throw e;
    }
  }

  private static Map<String, Object> view(Reservation reservation) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", "R" + reservation.id());
    view.put("itemId", ItemApi.itemId(reservation.itemId()));
    view.put("status", reservation.status().name().toLowerCase(Locale.ROOT));
    view.put("value", Money.toCents(reservation.price()));
    // 数据库里存的是服务器本地时间，对外补上时区偏移，客户端不必猜容器的时区
    view.put("expiresAt", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
        reservation.expireTime().atZone(ZoneId.systemDefault())));
    return view;
  }
}
