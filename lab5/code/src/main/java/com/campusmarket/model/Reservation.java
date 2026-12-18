package com.campusmarket.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 预约记录，price 为预约发起时锁定的价格快照。
 *
 * @param id 预约编号
 * @param itemId 商品编号
 * @param itemTitle 商品标题（查询时联表得到）
 * @param buyerId 买家编号
 * @param buyerName 买家昵称
 * @param sellerId 卖家编号
 * @param sellerName 卖家昵称
 * @param price 锁定价格
 * @param status 预约状态
 * @param cancelType 取消类型，仅已取消的预约有值
 * @param reason 取消、拒绝或终止原因
 * @param createTime 发起时间
 * @param expireTime 卖家确认截止时间
 * @param confirmTime 卖家确认时间
 * @param finishTime 完成或取消时间
 */
public record Reservation(long id, long itemId, String itemTitle, long buyerId, String buyerName,
    long sellerId, String sellerName, BigDecimal price, ReservationStatus status,
    CancelType cancelType, String reason, LocalDateTime createTime, LocalDateTime expireTime,
    LocalDateTime confirmTime, LocalDateTime finishTime) {

  /** 生成界面上显示的预约单号，例如 R20261110-0012。 */
  public String number() {
    return String.format("R%04d%02d%02d-%04d", createTime.getYear(),
        createTime.getMonthValue(), createTime.getDayOfMonth(), id);
  }

  /** 截至给定时间是否已经超过卖家确认期限。 */
  public boolean isExpiredAt(LocalDateTime now) {
    return status == ReservationStatus.WAITING && !now.isBefore(expireTime);
  }
}
