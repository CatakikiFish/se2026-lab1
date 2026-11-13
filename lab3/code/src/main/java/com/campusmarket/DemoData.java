package com.campusmarket;

import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.Reservation;
import com.campusmarket.model.User;
import com.campusmarket.repository.UserRepository;
import java.util.List;

/**
 * 首次启动时写入的演示数据。所有数据都通过业务服务写入，因此也会产生完整的操作日志。
 */
public final class DemoData {

  /** 演示管理员账号。 */
  public static final String ADMIN_ACCOUNT = "admin";
  /** 演示管理员密码。 */
  public static final String ADMIN_PASSWORD = "Admin123";
  /** 演示普通用户的统一密码。 */
  public static final String USER_PASSWORD = "abc123";

  private DemoData() {
  }

  /**
   * 数据库中没有任何用户时写入演示数据。
   *
   * @return 是否写入了数据
   */
  public static boolean seedIfEmpty(AppContext app) {
    if (new UserRepository(app.db()).count() > 0) {
      return false;
    }
    app.db().run(() -> seed(app));
    return true;
  }

  private static void seed(AppContext app) {
    User admin = app.auth().createAdmin(ADMIN_ACCOUNT, "平台管理员", ADMIN_PASSWORD);
    User lin = app.auth().register("251840001", "林同学", USER_PASSWORD, "微信 lin_2025");
    User wang = app.auth().register("251840002", "王同学", USER_PASSWORD, "微信 wang_shu");
    final User chen = app.auth().register("13800138003", "陈同学", USER_PASSWORD, "手机 13800138003");
    final User zhou = app.auth().register("251840004", "周同学", USER_PASSWORD, "微信 zhou_wh2005");

    final Item calculator = published(app, admin, lin, "卡西欧 fx-991CN X 科学计算器", Category.DIGITAL,
        "95", "九成新", "考研用过一年，功能完好，附原装保护壳。");
    final Item headphone = published(app, admin, lin, "索尼 WH-CH520 头戴蓝牙耳机", Category.DIGITAL,
        "150", "九五新", "音质不错，续航 40 小时，因换新出。");
    published(app, admin, lin, "小米移动电源 20000mAh 快充版", Category.DIGITAL, "60", "八成新",
        "支持双向快充，外壳有轻微划痕。");
    published(app, admin, wang, "罗技 M330 静音无线鼠标", Category.DIGITAL, "50", "九成新",
        "静音按键，适合宿舍和图书馆使用。");
    published(app, admin, wang, "高等数学（同济第八版）上下册", Category.BOOKS, "35", "八成新",
        "有少量笔记，不影响阅读。");
    published(app, admin, wang, "考研英语真题解析 2026 版", Category.BOOKS, "28", "九成新",
        "只做了前三套，后面全新。");
    final Item lamp = published(app, admin, chen, "飞利浦 USB 护眼台灯（宿舍可用）", Category.DAILY,
        "68", "七成新", "三档亮度可调，宿舍限电也能用。");
    published(app, admin, chen, "宿舍折叠小桌板", Category.DAILY, "25", "八成新",
        "床上桌，可折叠，适合上铺。");
    final Item basketball = published(app, admin, zhou, "斯伯丁 7 号篮球", Category.SPORTS, "60",
        "八成新", "室内外通用，手感好，气很足。");
    published(app, admin, zhou, "羽毛球拍双拍套装", Category.SPORTS, "80", "九成新",
        "送一筒羽毛球，适合入门。");
    published(app, admin, chen, "优衣库摇粒绒外套 L 码", Category.CLOTHING, "45", "九成新",
        "只穿过几次，已清洗。");
    app.items().publish(lin, form("Kindle Paperwhite 4 带保护套", Category.DIGITAL, "380",
        "八成新", "屏幕无划痕，电池健康。"), null);
    app.items().saveDraft(lin, form("二手显示器 24 寸", Category.DIGITAL, "300", "八成新",
        "还在整理配件，稍后上架。"), null);

    app.reservations().reserve(chen, calculator.id(), calculator.version(), null);
    Reservation confirmed = app.reservations().reserve(zhou, headphone.id(),
        headphone.version(), null);
    app.reservations().confirm(lin, confirmed.id());
    Reservation done = app.reservations().reserve(lin, basketball.id(),
        basketball.version(), null);
    app.reservations().confirm(zhou, done.id());
    app.reservations().complete(lin, done.id());
    Reservation cancelled = app.reservations().reserve(wang, lamp.id(), lamp.version(), null);
    app.reservations().cancel(wang, cancelled.id());
    app.reports().submit(wang, lamp.id(), "虚假信息", "图片与实物不符，描述的亮度档位也不对。");
  }

  private static Item published(AppContext app, User admin, User seller, String title,
      Category category, String price, String quality, String description) {
    Item item = app.items().publish(seller, form(title, category, price, quality, description),
        null);
    return app.items().review(admin, item.id(), true, "", item.version());
  }

  private static ItemForm form(String title, Category category, String price, String quality,
      String description) {
    return new ItemForm(title, category, price, quality, description, List.of());
  }
}
