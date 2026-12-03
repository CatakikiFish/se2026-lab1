package com.campusmarket.model;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 个人统计结果。
 *
 * @param itemCountByStatus 作为卖家各状态的商品数
 * @param soldCount 卖出件数
 * @param soldAmount 累计卖出金额
 * @param reservedCount 作为买家预约成功的次数
 * @param boughtCount 作为买家已完成的次数
 * @param spentAmount 累计消费金额
 */
public record UserStats(Map<ItemStatus, Long> itemCountByStatus, long soldCount,
    BigDecimal soldAmount, long reservedCount, long boughtCount, BigDecimal spentAmount) {

  /** 构造时复制统计表。 */
  public UserStats {
    itemCountByStatus = Map.copyOf(itemCountByStatus);
  }

  /** 返回某个状态下的商品数，没有时返回 0。 */
  public long countOf(ItemStatus status) {
    return itemCountByStatus.getOrDefault(status, 0L);
  }
}
