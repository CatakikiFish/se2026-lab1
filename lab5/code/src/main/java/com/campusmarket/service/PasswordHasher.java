package com.campusmarket.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.mindrot.jbcrypt.BCrypt;

/**
 * BCrypt 密码哈希（REQ-015），工作因子不低于 10。
 *
 * <p>BCrypt 只使用密码的前 72 个字节。实验五的接口允许 128 个 Unicode 字符的密码（最多 512 字节），
 * 两个前 72 字节相同的长密码会被当成同一个，所以先用 SHA-256 把密码压缩成 44 个字符，再交给 BCrypt。
 */
public class PasswordHasher {

  /** 需求规定的最小工作因子。 */
  public static final int MIN_COST = 10;

  /** jBCrypt 0.4 只支持 $2a$，工作因子 4 ~ 30，盐和哈希只能使用 BCrypt 的 64 个字符。 */
  private static final Pattern FORMAT =
      Pattern.compile("^\\$2a\\$(0[4-9]|[12]\\d|30)\\$[./A-Za-z0-9]{53}$");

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
    return BCrypt.hashpw(digest(plain), BCrypt.gensalt(cost));
  }

  /** 校验明文与哈希是否匹配，哈希格式不合法时返回 false。 */
  public boolean matches(String plain, String hash) {
    if (plain == null || hash == null || !FORMAT.matcher(hash).matches()) {
      return false;
    }
    try {
      return BCrypt.checkpw(digest(plain), hash);
    } catch (IllegalArgumentException e) {
      // 格式检查之外 jBCrypt 仍可能拒绝的哈希，同样按“不匹配”处理
      return false;
    }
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

  /** 任意长度的密码统一变成 44 个字符的 Base64 摘要，不会超过 BCrypt 的 72 字节上限。 */
  private static String digest(String plain) {
    try {
      byte[] sha = MessageDigest.getInstance("SHA-256")
          .digest(plain.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(sha);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
    }
  }
}
