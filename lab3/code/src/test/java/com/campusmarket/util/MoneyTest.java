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
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

  @ParameterizedTest
  @CsvSource({"45.50, 45.50", "45.5, 45.50", "95, 95.00", "0.01, 0.01", "99999.99, 99999.99",
      "' 12.3 ', 12.30", "007, 7.00"})
  void parsesLegalPrices(String input, String expected) {
    assertEquals(new BigDecimal(expected), Money.parsePrice(input));
  }

  @ParameterizedTest
  @CsvSource({"-10, 价格必须大于 0", "0, 价格必须大于 0", "0.00, 价格必须大于 0",
      "abc, 价格只能填写数字", "19.999, 价格最多保留两位小数", "100000, 价格不能超过",
      "1e3, 价格只能填写数字", "'12,5', 价格只能填写数字"})
  void rejectsIllegalPricesWithSpecificMessage(String input, String messagePart) {
    BusinessException e = assertThrows(BusinessException.class, () -> Money.parsePrice(input));
    assertEquals(ErrorCode.VALIDATION, e.code());
    assertTrue(e.getMessage().contains(messagePart), e.getMessage());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   "})
  void rejectsBlankPrice(String input) {
    BusinessException e = assertThrows(BusinessException.class, () -> Money.parsePrice(input));
    assertEquals("价格不能为空", e.getMessage());
  }

  @Test
  void rejectsNullPrice() {
    assertThrows(BusinessException.class, () -> Money.parsePrice(null));
  }

  @Test
  void parsesBounds() {
    assertNull(Money.parseBound(""));
    assertNull(Money.parseBound(null));
    assertEquals(new BigDecimal("50"), Money.parseBound(" 50 "));
    assertThrows(BusinessException.class, () -> Money.parseBound("-1"));
    assertThrows(BusinessException.class, () -> Money.parseBound("十块"));
  }

  @Test
  void convertsBetweenYuanAndCents() {
    assertEquals(4550, Money.toCents(new BigDecimal("45.50")));
    assertEquals(new BigDecimal("45.50"), Money.fromCents(4550));
    assertEquals(new BigDecimal("0.00"), Money.fromCents(0));
  }

  @Test
  void formatsForDisplay() {
    assertEquals("¥95.00", Money.format(new BigDecimal("95")));
    assertEquals("¥0.00", Money.format(null));
  }
}
