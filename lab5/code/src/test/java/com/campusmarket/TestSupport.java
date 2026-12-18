package com.campusmarket;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.Category;
import com.campusmarket.model.Item;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.User;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;

/**
 * 服务层测试的公共准备：内存数据库、可调时钟、一个管理员和三个普通用户。
 */
public abstract class TestSupport {

  /** 统一的测试密码。 */
  protected static final String PASSWORD = "abc123";

  protected MutableClock clock;
  protected AppContext app;
  protected User admin;
  protected User seller;
  protected User buyer;
  protected User other;

  @BeforeEach
  void setUpContext() {
    clock = new MutableClock(LocalDateTime.of(2026, 11, 10, 9, 0));
    app = AppContext.open("jdbc:sqlite::memory:", clock);
    admin = app.auth().createAdmin("admin", "管理员", "Admin123");
    seller = app.auth().register("251840001", "林同学", PASSWORD, "微信 lin");
    buyer = app.auth().register("251840002", "王同学", PASSWORD, "微信 wang");
    other = app.auth().register("13800138000", "陈同学", PASSWORD, "手机 13800138000");
  }

  @AfterEach
  void tearDownContext() {
    app.close();
  }

  /** 构造一个合法的商品表单。 */
  protected static ItemForm form(String title, Category category, String price) {
    return new ItemForm(title, category, price, "九成新", title + " 的描述", List.of());
  }

  /** 由 seller 发布并经管理员审核通过的商品。 */
  protected Item publishedItem(String title, Category category, String price) {
    Item item = app.items().publish(seller, form(title, category, price), null);
    return app.items().review(admin, item.id(), true, "", item.version());
  }

  /** 默认的已发布商品。 */
  protected Item publishedItem() {
    return publishedItem("卡西欧 fx-991CN X 计算器", Category.DIGITAL, "95");
  }

  /** 断言抛出指定类型的业务异常，并返回该异常以便继续检查提示语。 */
  protected static BusinessException assertBusiness(ErrorCode code, Executable executable) {
    BusinessException e = Assertions.assertThrows(BusinessException.class, executable);
    Assertions.assertEquals(code, e.code(), e.getMessage());
    return e;
  }
}
