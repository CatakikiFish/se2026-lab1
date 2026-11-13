package com.campusmarket.model;

/**
 * 预约被取消的具体原因类型。
 */
public enum CancelType {
  BUYER_CANCEL("买家取消"),
  SELLER_REJECT("卖家拒绝"),
  SELLER_TERMINATE("卖家终止交易"),
  TIMEOUT("超时未确认"),
  VIOLATION("商品违规下架");

  private final String label;

  CancelType(String label) {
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
