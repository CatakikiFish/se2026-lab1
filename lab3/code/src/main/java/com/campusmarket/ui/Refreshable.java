package com.campusmarket.ui;

/**
 * 可以重新加载数据的页面。
 */
public interface Refreshable {

  /** 重新从服务层加载数据。 */
  void refresh();
}
