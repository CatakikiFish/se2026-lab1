package com.campusmarket.model;

import java.util.List;

/**
 * 分页查询结果。
 *
 * @param rows 当前页数据
 * @param total 总条数
 * @param page 当前页码
 * @param size 每页条数
 * @param <T> 数据类型
 */
public record PageResult<T>(List<T> rows, long total, int page, int size) {

  /** 构造时复制数据列表。 */
  public PageResult {
    rows = List.copyOf(rows);
  }

  /** 总页数，至少为 1。 */
  public int totalPages() {
    return (int) Math.max(1, (total + size - 1) / size);
  }
}
