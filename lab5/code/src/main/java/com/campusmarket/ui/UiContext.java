package com.campusmarket.ui;

import com.campusmarket.AppContext;
import com.campusmarket.model.User;
import java.awt.Window;

/**
 * 各页面共享的界面上下文。
 */
public interface UiContext {

  /** 应用上下文。 */
  AppContext app();

  /**
   * 当前登录用户。每次调用都会重新校验会话，失效时抛出未登录异常。
   *
   * @return 当前用户
   */
  User user();

  /** 刷新所有页面的数据。 */
  void refreshAll();

  /** 主窗口，用作对话框的父窗口。 */
  Window window();
}
