package com.campusmarket.model;

/**
 * 预约状态。
 */
public enum ReservationStatus {
  WAITING("待卖家确认"),
  CONFIRMED("已确认待交付"),
  COMPLETED("已完成"),
  CANCELLED("已取消");

  private final String label;

  ReservationStatus(String label) {
    this.label = label;
  }

  /** 返回中文名称。 */
  public String label() {
    return label;
  }

  /** 是否为有效预约（待确认或已确认），同一商品同一时间最多只有一条。 */
  public boolean isActive() {
    return this == WAITING || this == CONFIRMED;
  }

  @Override
  public String toString() {
    return label;
  }
}
