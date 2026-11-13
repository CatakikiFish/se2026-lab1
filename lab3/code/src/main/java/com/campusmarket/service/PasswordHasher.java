package com.campusmarket.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.mindrot.jbcrypt.BCrypt;

/**
 * BCrypt 密码哈希（REQ-015），工作因子不低于 10。
 */
public class PasswordHasher {

  /** 需求规定的最小工作因子。 */
  public static final int MIN_COST = 10;

  private static final Pattern FORMAT = Pattern.compile("^\\$2[aby]\\$(\\d{2})\\$.{53}$");

  private final int cost;

  /** 使用默认工作因子 10。 */
  public PasswordHasher() {
    this(MIN_COST);
  }

  /**
   * 使用指定工作因子。
   *
   * @param cost 工作因子，不能小于 10
   */
  public PasswordHasher(int cost) {
    if (cost < MIN_COST) {
      throw new IllegalArgumentException("BCrypt 工作因子不能小于 " + MIN_COST);
    }
    this.cost = cost;
  }

  /** 计算加盐哈希。 */
  public String hash(String plain) {
    return BCrypt.hashpw(plain, BCrypt.gensalt(cost));
  }

  /** 校验明文与哈希是否匹配，哈希格式不合法时返回 false。 */
  public boolean matches(String plain, String hash) {
    if (plain == null || hash == null || !FORMAT.matcher(hash).matches()) {
      return false;
    }
    return BCrypt.checkpw(plain, hash);
  }

  /**
   * 解析哈希中的工作因子。
   *
   * @return 工作因子；格式不合法时返回 -1
   */
  public static int costOf(String hash) {
    Matcher matcher = FORMAT.matcher(hash == null ? "" : hash);
    return matcher.matches() ? Integer.parseInt(matcher.group(1)) : -1;
  }
}
