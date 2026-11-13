package com.campusmarket.exception;

/**
 * 业务错误类型，对应需求中 400/401/403/404/409 等不同的拦截场景。
 */
public enum ErrorCode {
  VALIDATION("输入不合法"),
  UNAUTHORIZED("未登录"),
  FORBIDDEN("无权操作"),
  NOT_FOUND("数据不存在"),
  CONFLICT("操作冲突"),
  STALE_STATE("状态已过期");

  private final String title;

  ErrorCode(String title) {
    this.title = title;
  }

  /** 返回用于提示框标题的中文名称。 */
  public String title() {
    return title;
  }
}
