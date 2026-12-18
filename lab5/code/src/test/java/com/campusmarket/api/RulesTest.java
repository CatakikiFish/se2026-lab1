package com.campusmarket.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.campusmarket.model.AccountStatus;
import com.campusmarket.model.Role;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 公共约定中的字段规则：边界值与类型。
 */
class RulesTest {

  private static void assertInvalid(Runnable action) {
    ApiException e = assertThrows(ApiException.class, action::run);
    assertEquals(422, e.status());
    assertEquals("INVALID_REQUEST", e.code());
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "a.b", "a_b-c.d9", "abcdefghijklmnopqrstuvwxyz012345"})
  void acceptsValidUsernames(String username) {
    assertEquals(username, Rules.username(username));
  }

  @ParameterizedTest
  @ValueSource(strings = {"ab", "Abc", "1abc", "_abc", "abc!", "ab c",
      "abcdefghijklmnopqrstuvwxyz0123456", "ａbc"})
  void rejectsInvalidUsernames(String username) {
    assertInvalid(() -> Rules.username(username));
  }

  @Test
  void passwordLengthCountsUnicodeScalars() {
    assertEquals("12345678", Rules.password("12345678"));
    assertEquals("😀".repeat(128), Rules.password("😀".repeat(128)));
    assertEquals("        ", Rules.password("        "));
    assertInvalid(() -> Rules.password("1234567"));
    assertInvalid(() -> Rules.password("😀".repeat(129)));
    assertInvalid(() -> Rules.password("1234567\ud800"));
    assertInvalid(() -> Rules.password(null));
    assertInvalid(() -> Rules.password(new BigDecimal(12345678)));
  }

  @Test
  void displayNameRules() {
    assertEquals("测试买家", Rules.displayName("测试买家"));
    assertEquals(" a ", Rules.displayName(" a "));
    assertEquals("x".repeat(80), Rules.displayName("x".repeat(80)));
    assertEquals("　", Rules.displayName("　"));
    assertInvalid(() -> Rules.displayName(""));
    assertInvalid(() -> Rules.displayName("   "));
    assertInvalid(() -> Rules.displayName("x".repeat(81)));
    assertInvalid(() -> Rules.displayName("a\nb"));
    assertInvalid(() -> Rules.displayName("a\u007fb"));
    assertInvalid(() -> Rules.displayName(Json.NULL));
  }

  @Test
  void rolesAndStatuses() {
    assertEquals(Role.USER, Rules.role("buyer"));
    assertEquals(Role.ADMIN, Rules.role("admin"));
    assertEquals(AccountStatus.DISABLED, Rules.status("disabled"));
    assertInvalid(() -> Rules.role("seller"));
    assertInvalid(() -> Rules.role(""));
    assertInvalid(() -> Rules.role("ADMIN"));
    assertInvalid(() -> Rules.status("banned"));
    assertInvalid(() -> Rules.status(Boolean.TRUE));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0", "990", "990.0", "9.9e2", "1e6", "1000000.000"})
  void acceptsIntegralValuesInRange(String text) {
    long expected = new BigDecimal(text).longValueExact();
    assertEquals(expected, Rules.value(new BigDecimal(text)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"9.9", "0.5", "-1", "1000001", "1e7", "1e-1"})
  void rejectsFractionsAndOutOfRangeValues(String text) {
    assertInvalid(() -> Rules.value(new BigDecimal(text)));
  }

  @Test
  void rejectsNonNumericValues() {
    assertInvalid(() -> Rules.value(null));
    assertInvalid(() -> Rules.value("990"));
    assertInvalid(() -> Rules.value(Boolean.TRUE));
    assertInvalid(() -> Rules.value(Json.NULL));
    assertInvalid(() -> Rules.value(Json.UNREPRESENTABLE_NUMBER));
  }

  @Test
  void unknownFieldsAreRejected() {
    Rules.onlyFields(Map.of("value", 1), "value");
    assertInvalid(() -> Rules.onlyFields(Map.of("value", 1, "role", "x"), "value"));
  }

  @Test
  void resourceIdFormat() {
    assertEquals(true, Rules.isResourceId("I7"));
    assertEquals(true, Rules.isResourceId("a".repeat(64)));
    assertEquals(false, Rules.isResourceId(""));
    assertEquals(false, Rules.isResourceId("-a"));
    assertEquals(false, Rules.isResourceId("a".repeat(65)));
    assertEquals(false, Rules.isResourceId(null));
  }
}
