package com.campusmarket.repository;

/**
 * LIKE 模糊匹配的参数：转义用户输入中的 \、% 和 _，SQL 中需要配合 ESCAPE '\' 使用。
 */
final class LikePattern {

  private LikePattern() {
  }

  /** 生成“包含该文本”的匹配模式，例如 50% 转为 %50\%%。 */
  static String contains(String text) {
    String escaped = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    return "%" + escaped + "%";
  }
}
