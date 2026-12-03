package com.campusmarket.fuzz;

import com.campusmarket.service.PasswordHasher;
import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;

/**
 * 模糊测试：登录时的密码校验 PasswordHasher.matches（REQ-015）。
 *
 * <p>matches 的约定是“哈希格式不合法时返回 false”。模糊器按 BCrypt 哈希的结构
 * （$2 + 版本 + $ + 两位工作因子 + $ + 53 个字符）生成输入，每一段都可以取到不合法的值。
 * 合法但计算很慢的工作因子（7 ~ 30）换成 4，避免单次执行过慢。
 */
class PasswordHasherFuzzTest {

  private static final String BCRYPT_CHARS =
      "./ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
  private static final Character[] MINORS = {'a', 'b', 'x', 'y'};
  private static final PasswordHasher HASHER = new PasswordHasher();

  @FuzzTest(maxDuration = "60s")
  void matchesNeverThrows(FuzzedDataProvider data) {
    String plain = data.consumeString(16);
    char minor = data.pickValue(MINORS);
    int cost = data.consumeInt(0, 99);
    if (cost >= 7 && cost <= 30) {
      cost = 4;
    }
    StringBuilder hash = new StringBuilder(String.format("$2%c$%02d$", minor, cost));
    for (int i = 0; i < 53; i++) {
      hash.append(data.consumeBoolean() ? data.consumeChar()
          : BCRYPT_CHARS.charAt(data.consumeInt(0, BCRYPT_CHARS.length() - 1)));
    }
    HASHER.matches(plain, hash.toString());
  }
}
