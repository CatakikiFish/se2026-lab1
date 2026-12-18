package com.campusmarket.model;

/**
 * 举报处理状态。
 */
public enum ReportStatus {
  PENDING("待处理"),
  ACCEPTED("属实已下架"),
  DISMISSED("不属实已驳回");

  private final String label;

  ReportStatus(String label) {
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
