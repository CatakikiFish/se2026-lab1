package com.campusmarket.model;

/**
 * 商品分类，与需求 REQ-005 中约定的五个分类一一对应。
 */
public enum Category {
  DIGITAL("数码电子"),
  BOOKS("教材书籍"),
  DAILY("生活日用"),
  SPORTS("文体器材"),
  CLOTHING("服饰鞋包");

  private final String label;

  Category(String label) {
    this.label = label;
  }

  /** 返回中文名称。 */
  public String label() {
    return label;
  }

  @Override
  public String toString() {
    return label;
  }
}
