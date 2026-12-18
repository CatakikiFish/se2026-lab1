package com.campusmarket.fuzz;

import com.campusmarket.AppContext;
import com.campusmarket.DemoData;
import com.campusmarket.exception.BusinessException;
import com.campusmarket.model.ItemQuery;
import com.campusmarket.util.Money;
import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;
import java.time.Clock;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

/**
 * 模糊测试：商品市场按价格区间查询（REQ-005）。
 *
 * <p>最低价和最高价由模糊器生成，字符取自数字、小数点、负号和空格，模拟用户在查询框中的
 * 任意输入。约定：任何输入都只能得到查询结果或业务提示（BusinessException），不能出现
 * 其他异常，否则界面上会显示“系统繁忙”。
 */
class SearchPriceFuzzTest {

  private static final String ALPHABET = "0123456789.- ";

  private static AppContext app;

  @BeforeAll
  static void openDatabase() {
    app = AppContext.open("jdbc:sqlite::memory:", Clock.systemDefaultZone());
    DemoData.seedIfEmpty(app);
  }

  @AfterAll
  static void closeDatabase() {
    app.close();
  }

  @FuzzTest(maxDuration = "60s")
  void searchByPriceRange(FuzzedDataProvider data) {
    String min = numeric(data.consumeBytes(data.consumeInt(0, 30)));
    String max = numeric(data.consumeRemainingAsBytes());
    try {
      ItemQuery query = new ItemQuery(null, null, Money.parseBound(min), Money.parseBound(max),
          null, null, 1, ItemQuery.DEFAULT_SIZE);
      app.items().search(query);
    } catch (BusinessException expected) {
      // 输入不合法时给出中文提示，属于预期结果
    }
  }

  private static String numeric(byte[] bytes) {
    StringBuilder text = new StringBuilder();
    for (byte b : bytes) {
      text.append(ALPHABET.charAt((b & 0xFF) % ALPHABET.length()));
    }
    return text.toString();
  }
}
