package com.campusmarket.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.ErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 单元测试：价格解析与换算（REQ-002 发布商品的价格校验、REQ-005 按价格区间查询）。
 *
 * <p>按等价类和边界值设计用例，编号与实验报告中的用例表一致：V 为有效等价类，
 * I 为无效等价类，B 为边界值。
 */
class MoneyTest {

  // ---------- parsePrice：发布商品时的价格 ----------

  @ParameterizedTest(name = "{2}：{0} → {1}")
  @CsvSource({
      "95, 95.00, V1 整数",
      "45.5, 45.50, V2 一位小数",
      "45.50, 45.50, V3 两位小数",
      "' 12.3 ', 12.30, V4 首尾有空格",
      "007, 7.00, V5 前导零",
      "0.01, 0.01, B1 最小合法值",
      "99999.99, 99999.99, B2 最大合法值"})
  void parsesLegalPrices(String input, String expected, String caseId) {
    assertEquals(new BigDecimal(expected), Money.parsePrice(input), caseId);
  }

  @ParameterizedTest(name = "I1 空输入：[{0}]")
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  void rejectsBlankPrice(String input) {
    assertValidation("价格不能为空", () -> Money.parsePrice(input));
  }

  @ParameterizedTest(name = "{2}：{0}")
  @CsvSource({
      "-10, 价格必须大于 0, I2 负数",
      "0, 价格必须大于 0, B3 零",
      "0.00, 价格必须大于 0, B3 零（带小数）",
      "abc, 价格只能填写数字, I3 字母",
      "1e3, 价格只能填写数字, I3 科学计数法",
      "'12,5', 价格只能填写数字, I3 逗号作小数点",
      "１２, 价格只能填写数字, I3 全角数字",
      "'1.', 价格只能填写数字, I3 只有小数点",
      "19.999, 价格最多保留两位小数, I4 三位小数",
      "0.001, 价格最多保留两位小数, I4 三位小数且小于最小值",
      "100000, 价格不能超过, B4 刚超过最大值",
      "100000.00, 价格不能超过, B4 刚超过最大值（带小数）"})
  void rejectsIllegalPricesWithSpecificMessage(String input, String messagePart, String caseId) {
    assertValidation(messagePart, () -> Money.parsePrice(input));
  }

  // ---------- parseBound：查询条件中的价格上下限 ----------

  @ParameterizedTest(name = "V6 未填写：[{0}]")
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  void emptyBoundMeansNoLimit(String input) {
    assertNull(Money.parseBound(input));
  }

  @ParameterizedTest(name = "{2}：{0}")
  @CsvSource({
      "' 50 ', 50, V7 普通边界值",
      "0, 0, B5 下限可以为 0",
      "99999.99, 99999.99, B6 最大价格"})
  void parsesLegalBounds(String input, String expected, String caseId) {
    assertEquals(new BigDecimal(expected), Money.parseBound(input), caseId);
  }

  @ParameterizedTest(name = "{1}：{0}")
  @CsvSource({
      "-1, I5 负数",
      "十块, I5 非数字",
      "100000, B7 超过最大价格",
      "99999999999999999999, B7 Jazzer 崩溃用例：20 位数字",
      "8111111111111111111, B7 Jazzer 崩溃用例：19 位数字"})
  void rejectsIllegalBounds(String input, String caseId) {
    BusinessException e = assertThrows(BusinessException.class, () -> Money.parseBound(input),
        caseId);
    assertEquals(ErrorCode.VALIDATION, e.code());
  }

  // ---------- 元与分的换算、显示 ----------

  @ParameterizedTest(name = "{0} 元 = {1} 分")
  @CsvSource({"45.50, 4550", "0.00, 0", "0.01, 1", "99999.99, 9999999"})
  void convertsBothWays(String yuan, long cents) {
    assertEquals(cents, Money.toCents(new BigDecimal(yuan)));
    assertEquals(new BigDecimal(yuan), Money.fromCents(cents));
  }

  @Test
  void roundsHalfUpWhenConvertingToCents() {
    assertEquals(1, Money.toCents(new BigDecimal("0.005")));
    assertEquals(0, Money.toCents(new BigDecimal("0.004")));
  }

  @ParameterizedTest(name = "{0} 显示为 {1}")
  @CsvSource({"95, ¥95.00", "0.1, ¥0.10", "1.005, ¥1.01"})
  void formatsForDisplay(String yuan, String expected) {
    assertEquals(expected, Money.format(new BigDecimal(yuan)));
  }

  @Test
  void formatsNullAsZero() {
    assertEquals("¥0.00", Money.format(null));
  }

  private static void assertValidation(String messagePart,
      org.junit.jupiter.api.function.Executable executable) {
    BusinessException e = assertThrows(BusinessException.class, executable);
    assertEquals(ErrorCode.VALIDATION, e.code());
    assertTrue(e.getMessage().contains(messagePart), e.getMessage());
  }
}
