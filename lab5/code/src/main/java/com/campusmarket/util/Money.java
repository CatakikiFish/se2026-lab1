package com.campusmarket.util;

import com.campusmarket.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

/**
 * 金额工具：解析与校验价格、元与分之间的转换、格式化显示。
 */
public final class Money {

  /** 允许的最高价格。 */
  public static final BigDecimal MAX_PRICE = new BigDecimal("99999.99");

  private static final Pattern NUMBER = Pattern.compile("^\\d+(\\.\\d+)?$");
  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  private Money() {
  }

  /**
   * 解析并校验商品价格（REQ-002）：必须为大于 0、不超过 99999.99、最多两位小数的数字。
   *
   * @param text 用户输入
   * @return 价格（两位小数）
   * @throws BusinessException 输入不合法时，提示具体原因
   */
  public static BigDecimal parsePrice(String text) {
    return parsePrice(text, false);
  }

  /**
   * 解析并校验商品价格。allowFree 为 true 时允许 0 元，用于管理员录入的免费赠送商品（实验五）。
   *
   * @param text 用户输入
   * @param allowFree 是否允许 0 元
   * @return 价格（两位小数）
   * @throws BusinessException 输入不合法时，提示具体原因
   */
  public static BigDecimal parsePrice(String text, boolean allowFree) {
    String positive = allowFree ? "价格不能为负数" : "价格必须大于 0";
    if (text == null || text.isBlank()) {
      throw BusinessException.validation("价格不能为空");
    }
    String value = text.trim();
    if (value.startsWith("-")) {
      throw BusinessException.validation(positive);
    }
    if (!NUMBER.matcher(value).matches()) {
      throw BusinessException.validation("价格只能填写数字，例如 45.50");
    }
    BigDecimal price = new BigDecimal(value);
    if (price.scale() > 2) {
      throw BusinessException.validation("价格最多保留两位小数");
    }
    if (price.signum() < 0 || (price.signum() == 0 && !allowFree)) {
      throw BusinessException.validation(positive);
    }
    if (price.compareTo(MAX_PRICE) > 0) {
      throw BusinessException.validation("价格不能超过 99999.99 元");
    }
    return price.setScale(2, RoundingMode.UNNECESSARY);
  }

  /**
   * 解析查询条件中的价格上下限，空输入返回 null。
   *
   * @param text 用户输入
   * @return 价格边界或 null
   * @throws BusinessException 非数字、负数或超过最高价格时
   */
  public static BigDecimal parseBound(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.trim();
    if (!NUMBER.matcher(value).matches()) {
      throw BusinessException.validation("价格区间输入不合法：请输入不小于 0 的数字");
    }
    BigDecimal bound = new BigDecimal(value);
    // 超过最高价格的边界没有意义，而且换算成分时会超出 long 的范围
    if (bound.compareTo(MAX_PRICE) > 0) {
      throw BusinessException.validation("价格区间不能超过 99999.99 元");
    }
    return bound;
  }

  /** 元转分。 */
  public static long toCents(BigDecimal yuan) {
    return yuan.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact();
  }

  /** 分转元。 */
  public static BigDecimal fromCents(long cents) {
    return BigDecimal.valueOf(cents).divide(HUNDRED).setScale(2, RoundingMode.UNNECESSARY);
  }

  /** 显示为 ¥95.00。 */
  public static String format(BigDecimal yuan) {
    BigDecimal value = yuan == null ? BigDecimal.ZERO : yuan;
    return "¥" + value.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }
}
