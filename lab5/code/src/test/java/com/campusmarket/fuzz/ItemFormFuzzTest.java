package com.campusmarket.fuzz;

import com.campusmarket.AppContext;
import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.Category;
import com.campusmarket.model.ItemForm;
import com.campusmarket.model.User;
import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

/**
 * 模糊测试：发布商品时的表单校验与保存（REQ-002）。
 *
 * <p>标题、价格、成色、描述都由模糊器任意生成，分类可能为空。约定：只能保存成功或得到
 * 业务提示，不能出现其他异常。
 */
class ItemFormFuzzTest {

  private static AppContext app;
  private static User seller;
  private static int saved;
  private static int rejected;

  @BeforeAll
  static void openDatabase() {
    app = AppContext.open("jdbc:sqlite::memory:", Clock.systemDefaultZone());
    seller = app.auth().register("251840001", "林同学", "abc123", "微信 lin");
  }

  @AfterAll
  static void closeDatabase() {
    System.out.printf("保存成功 %d 次，业务提示 %d 次%n", saved, rejected);
    app.close();
  }

  @FuzzTest(maxDuration = "60s")
  void saveArbitraryDraft(FuzzedDataProvider data) {
    Category category = data.consumeBoolean() ? null : data.pickValue(Category.values());
    ItemForm form = new ItemForm(data.consumeString(60), category, data.consumeString(24),
        data.consumeString(30), data.consumeString(600), List.of());
    try {
      app.items().saveDraft(seller, form, null);
      saved++;
    } catch (BusinessException expected) {
      // 表单不合法时给出中文提示，属于预期结果
      rejected++;
    }
  }
}
