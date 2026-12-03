package com.campusmarket.model;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 商品组合查询条件（REQ-005）。所有条件都可以为空，表示不限制。
 *
 * @param keyword 关键词，模糊匹配标题与描述
 * @param category 分类
 * @param minPrice 最低价
 * @param maxPrice 最高价
 * @param statuses 状态集合，为空时只查询已发布的商品
 * @param sort 排序方式
 * @param page 页码，从 1 开始
 * @param size 每页条数
 */
public record ItemQuery(String keyword, Category category, BigDecimal minPrice,
    BigDecimal maxPrice, Set<ItemStatus> statuses, Sort sort, int page, int size) {

  /** 默认每页条数。 */
  public static final int DEFAULT_SIZE = 8;

  /** 构造时规范化参数。 */
  public ItemQuery {
    keyword = keyword == null ? "" : keyword.trim();
    statuses = Collections.unmodifiableSet(statuses == null || statuses.isEmpty()
        ? EnumSet.of(ItemStatus.PUBLISHED) : EnumSet.copyOf(statuses));
    sort = sort == null ? Sort.NEWEST : sort;
    page = Math.max(page, 1);
    size = size <= 0 ? DEFAULT_SIZE : size;
  }

  /** 默认条件：已发布的商品，按最新发布排序，第一页。 */
  public static ItemQuery defaults() {
    return new ItemQuery(null, null, null, null, null, Sort.NEWEST, 1, DEFAULT_SIZE);
  }

  /** 返回换页后的条件。 */
  public ItemQuery withPage(int newPage) {
    return new ItemQuery(keyword, category, minPrice, maxPrice, statuses, sort, newPage, size);
  }

  /**
   * 排序方式。
   */
  public enum Sort {
    NEWEST("最新发布"),
    PRICE_ASC("价格从低到高"),
    PRICE_DESC("价格从高到低");

    private final String label;

    Sort(String label) {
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
}
