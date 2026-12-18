package com.campusmarket.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 商品。version 字段用于乐观锁，每次状态或内容变化都会加一。
 *
 * @param id 商品编号
 * @param sellerId 卖家编号
 * @param sellerName 卖家昵称（查询时联表得到）
 * @param title 标题
 * @param category 分类
 * @param price 价格，单位元，最多两位小数
 * @param quality 成色描述
 * @param description 详细描述
 * @param images 图片路径列表
 * @param status 状态
 * @param rejectReason 最近一次审核驳回理由
 * @param offReason 下架原因
 * @param version 版本号
 * @param createdAt 创建时间
 * @param updatedAt 最近修改时间
 */
public record Item(long id, long sellerId, String sellerName, String title, Category category,
    BigDecimal price, String quality, String description, List<String> images,
    ItemStatus status, String rejectReason, String offReason, int version,
    LocalDateTime createdAt, LocalDateTime updatedAt) {

  /** 构造时复制图片列表，保证记录不可变。 */
  public Item {
    images = images == null ? List.of() : List.copyOf(images);
  }
}
