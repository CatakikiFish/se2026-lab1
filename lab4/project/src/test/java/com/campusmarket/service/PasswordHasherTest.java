package com.campusmarket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * 实验四缺陷修复的回归测试：PasswordHasher.matches 遇到格式不合法的哈希时应返回 false，
 * 不能把 jBCrypt 的异常抛给登录流程。这些输入来自 Jazzer 模糊测试找到的崩溃。
 */
class PasswordHasherTest {

  private static final String SALT = "Fh6jZ5u6kF0dXrN0oJt8Ae4Ue1yH8b8oV0cK0vV7m3m1xQyD9Zq7W";

  private final PasswordHasher hasher = new PasswordHasher();

  @Test
  void acceptsOwnHash() {
    String hash = hasher.hash("abc123");
    assertTrue(hasher.matches("abc123", hash));
    assertFalse(hasher.matches("abc124", hash));
    assertEquals(PasswordHasher.MIN_COST, PasswordHasher.costOf(hash));
  }

  /** 各种不合法的哈希：不支持的版本、超出范围的工作因子、非 BCrypt 字符。 */
  static Stream<String> malformedHashes() {
    return Stream.of(
        "$2b$10$" + SALT,
        "$2y$10$" + SALT,
        "$2a$00$" + SALT,
        "$2a$03$" + SALT,
        "$2a$31$" + SALT,
        "$2a$99$" + SALT,
        "$2a$04$" + "!".repeat(53),
        "$2a$04$" + "" + "c".repeat(52),
        "$2a$04$" + "" + "c".repeat(51));
  }

  @ParameterizedTest
  @MethodSource("malformedHashes")
  void malformedHashReturnsFalseInsteadOfThrowing(String hash) {
    assertEquals(60, hash.length());
    assertFalse(hasher.matches("abc123", hash));
  }

  @Test
  void costOfRejectsUnsupportedFormats() {
    assertEquals(-1, PasswordHasher.costOf("$2b$10$" + SALT));
    assertEquals(-1, PasswordHasher.costOf("$2a$31$" + SALT));
    assertEquals(-1, PasswordHasher.costOf(null));
  }
}
