package com.campusmarket.api;

import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.User;
import com.campusmarket.service.ItemService;
import com.campusmarket.util.Money;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 业务记录接口 /v1/item。二手交易项目中一条记录就是一件商品，value 是商品标价（分）。
 *
 * <p>新增时客户端只提交价格，其余内容由这里补齐默认值后，交给桌面端同样使用的
 * {@link ItemService} 完成校验、写库和记录操作日志。
 */
final class ItemApi {

  /** 管理员录入商品时补齐的默认标题。 */
  static final String DEFAULT_TITLE = "平台代售商品";
  /** 默认分类。 */
  static final Category DEFAULT_CATEGORY = Category.DAILY;
  /** 默认成色。 */
  static final String DEFAULT_QUALITY = "未注明";
  /** 默认描述。 */
  static final String DEFAULT_DESCRIPTION = "管理员通过接口录入，只填写了标价，其余信息待补充。";

  private static final Pattern ITEM_ID = Pattern.compile("^I([1-9][0-9]{0,17})$");
  private static final Set<String> ID_PARAM = Set.of("id");

  private final ItemService items;
  private final Access access;

  ItemApi(ItemService items, Access access) {
    this.items = items;
    this.access = access;
  }

  /** GET /v1/item：带 id 时查询一条，省略 id 时查询全部未删除的商品。 */
  ApiResponse read(ApiRequest request) {
    User caller = access.caller(request);
    Map<String, String> query = request.query(ID_PARAM);
    if (!query.containsKey("id")) {
      List<Map<String, Object>> rows = items.listPresent(caller).stream()
          .map(ItemApi::view)
          .toList();
      return ApiResponse.of(200, Map.of("items", rows));
    }
    return ApiResponse.of(200, view(items.get(parseItemId(query.get("id")))));
  }

  /** POST /v1/item：仅业务管理员，正文只需要 value。 */
  ApiResponse create(ApiRequest request) {
    User admin = access.admin(request);
    request.query(Set.of());
    long cents = readValue(request);
    ItemForm form = new ItemForm(DEFAULT_TITLE, DEFAULT_CATEGORY, priceText(cents),
        DEFAULT_QUALITY, DEFAULT_DESCRIPTION, List.of());
    Item item = items.listByAdmin(admin, form);
    return ApiResponse.of(201, Map.of("id", itemId(item)));
  }

  /** PATCH /v1/item?id=：仅业务管理员，只修改价格。 */
  ApiResponse update(ApiRequest request) {
    User admin = access.admin(request);
    String id = requiredId(request);
    long cents = readValue(request);
    return ApiResponse.of(200, view(items.changePrice(admin, parseItemId(id), priceText(cents))));
  }

  /** DELETE /v1/item?id=：仅业务管理员。 */
  ApiResponse delete(ApiRequest request) {
    User admin = access.admin(request);
    items.remove(admin, parseItemId(requiredId(request)));
    return ApiResponse.noContent();
  }

  private static long readValue(ApiRequest request) {
    Map<String, Object> body = request.jsonObject();
    Rules.onlyFields(body, "value");
    return Rules.value(body.get("value"));
  }

  private static String requiredId(ApiRequest request) {
    String id = request.query(ID_PARAM).get("id");
    if (id == null) {
      throw ApiException.invalid("缺少查询参数 id");
    }
    return id;
  }

  /**
   * 把 I7 这样的记录 ID 换成数据库编号。格式不合规返回 422；格式合规但不是本服务生成的 ID 返回 404。
   */
  static long parseItemId(String id) {
    if (!Rules.isResourceId(id)) {
      throw ApiException.invalid("id 格式不正确");
    }
    Matcher matcher = ITEM_ID.matcher(id);
    if (!matcher.matches()) {
      throw ApiException.notFound("商品不存在或已被删除");
    }
    return Long.parseLong(matcher.group(1));
  }

  /** 分换算为业务层使用的“元”文本，例如 990 分为 9.90。 */
  private static String priceText(long cents) {
    return Money.fromCents(cents).toPlainString();
  }

  private static String itemId(Item item) {
    return itemId(item.id());
  }

  /** 数据库编号对应的记录 ID，例如 7 对应 I7。 */
  static String itemId(long id) {
    return "I" + id;
  }

  private static Map<String, Object> view(Item item) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", itemId(item));
    view.put("value", Money.toCents(item.price()));
    return view;
  }
}
