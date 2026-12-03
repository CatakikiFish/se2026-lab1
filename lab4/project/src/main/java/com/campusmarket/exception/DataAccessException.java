package com.campusmarket.exception;

/**
 * 数据库访问失败时抛出的非受检异常，界面层只显示通用中文提示，不暴露 SQL 细节。
 */
public class DataAccessException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * 创建数据访问异常。
   *
   * @param message 内部描述
   * @param cause 原始异常
   */
  public DataAccessException(String message, Throwable cause) {
    super(message, cause);
  }
}
