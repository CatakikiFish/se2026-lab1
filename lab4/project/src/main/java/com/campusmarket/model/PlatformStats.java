package com.campusmarket.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 平台统计结果。
 *
 * @param totalItems 商品总数
 * @param completedCount 已成交件数
 * @param completedAmount 累计成交金额
 * @param activeReservations 进行中的预约数
 * @param rows 按分类拆分的明细
 */
public record PlatformStats(long totalItems, long completedCount, BigDecimal completedAmount,
    long activeReservations, List<CategoryRow> rows) {

  /** 构造时复制明细列表。 */
  public PlatformStats {
    rows = List.copyOf(rows);
  }

  /**
   * 单个分类的统计行。
   *
   * @param category 分类
   * @param itemCount 商品数
   * @param completedCount 成交件数
   * @param completedAmount 成交金额
   */
  public record CategoryRow(Category category, long itemCount, long completedCount,
      BigDecimal completedAmount) {
  }
}
