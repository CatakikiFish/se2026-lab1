package com.campusmarket.model;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 商品状态，状态之间的合法流转与实验二的商品状态图保持一致。
 */
public enum ItemStatus {
  DRAFT("草稿"),
  PENDING("待审核"),
  PUBLISHED("已发布"),
  RESERVED("已预约"),
  CONFIRMED("已确认"),
  COMPLETED("已完成"),
  OFF_SHELF("已下架");

  private static final Map<ItemStatus, Set<ItemStatus>> TRANSITIONS = Map.of(
      DRAFT, EnumSet.of(PENDING, OFF_SHELF),
      PENDING, EnumSet.of(PUBLISHED, DRAFT),
      PUBLISHED, EnumSet.of(PENDING, RESERVED, OFF_SHELF),
      RESERVED, EnumSet.of(PUBLISHED, CONFIRMED, OFF_SHELF),
      CONFIRMED, EnumSet.of(PUBLISHED, COMPLETED, OFF_SHELF),
      COMPLETED, EnumSet.noneOf(ItemStatus.class),
      OFF_SHELF, EnumSet.noneOf(ItemStatus.class));

  private final String label;

  ItemStatus(String label) {
    this.label = label;
  }

  /** 返回中文名称。 */
  public String label() {
    return label;
  }

  /** 判断从当前状态能否直接流转到目标状态。 */
  public boolean canTransitTo(ItemStatus target) {
    return TRANSITIONS.get(this).contains(target);
  }

  /** 是否为终态（已完成或已下架）。 */
  public boolean isFinal() {
    return TRANSITIONS.get(this).isEmpty();
  }

  /** 卖家能否直接修改或主动下架，只有草稿和已发布状态可以。 */
  public boolean isEditableBySeller() {
    return this == DRAFT || this == PUBLISHED;
  }

  @Override
  public String toString() {
    return label;
  }
}
