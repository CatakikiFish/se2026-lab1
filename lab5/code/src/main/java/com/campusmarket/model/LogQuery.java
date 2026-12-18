package com.campusmarket.model;

import java.time.LocalDate;

/**
 * 操作日志查询条件（REQ-012）。所有条件都可以为空。
 *
 * @param from 起始日期（含）
 * @param to 截止日期（含）
 * @param operator 操作人名称或账号关键字
 * @param type 操作类型
 * @param itemId 目标商品编号
 */
public record LogQuery(LocalDate from, LocalDate to, String operator, LogType type,
    Long itemId) {

  /** 不带任何条件的查询。 */
  public static LogQuery all() {
    return new LogQuery(null, null, null, null, null);
  }
}
