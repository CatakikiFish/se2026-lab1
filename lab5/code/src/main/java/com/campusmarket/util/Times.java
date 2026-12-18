package com.campusmarket.util;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 时间格式化工具。数据库中统一使用定长格式，保证字符串比较与时间先后一致。
 */
public final class Times {

  private static final DateTimeFormatter STORAGE = DateTimeFormatter.ofPattern(
      "yyyy-MM-dd HH:mm:ss");
  private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

  private Times() {
  }

  /** 转为数据库存储格式，null 原样返回。 */
  public static String format(LocalDateTime time) {
    return time == null ? null : STORAGE.format(time);
  }

  /** 从数据库存储格式解析，null 原样返回。 */
  public static LocalDateTime parse(String text) {
    return text == null ? null : LocalDateTime.parse(text, STORAGE);
  }

  /** 界面上的短格式，例如 11-10 14:05。 */
  public static String shortText(LocalDateTime time) {
    return time == null ? "" : SHORT.format(time);
  }

  /** 界面上的完整格式。 */
  public static String fullText(LocalDateTime time) {
    return time == null ? "" : STORAGE.format(time);
  }

  /**
   * 解析界面输入的日期（yyyy-MM-dd），空字符串返回 null。
   *
   * @param text 用户输入
   * @return 日期，或 null
   * @throws IllegalArgumentException 格式不正确时
   */
  public static LocalDate parseDay(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(text.trim(), DAY);
    } catch (java.time.format.DateTimeParseException e) {
      throw new IllegalArgumentException("日期格式应为 yyyy-MM-dd", e);
    }
  }

  /** 把剩余时长显示为“剩余 30 小时 52 分”。 */
  public static String remaining(LocalDateTime now, LocalDateTime deadline) {
    Duration left = Duration.between(now, deadline);
    if (left.isNegative() || left.isZero()) {
      return "已超时";
    }
    return String.format("剩余 %d 小时 %d 分", left.toHours(), left.toMinutesPart());
  }
}
