package com.campusmarket.exception;

/**
 * 业务异常。message 一律是可以直接展示给用户的中文提示。
 *
 * <p>实验五增加了可选的 reason：同一类错误需要细分时（例如两种 409），
 * HTTP 入口用它作为响应中的机器码，桌面界面仍然只看 code 和 message。
 */
public class BusinessException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final ErrorCode code;
  private final String reason;

  /**
   * 创建业务异常。
   *
   * @param code 错误类型
   * @param message 中文提示
   */
  public BusinessException(ErrorCode code, String message) {
    this(code, null, message);
  }

  /**
   * 创建带细分原因的业务异常。
   *
   * @param code 错误类型
   * @param reason 机器可读的细分原因，例如 USERNAME_TAKEN；没有时为 null
   * @param message 中文提示
   */
  public BusinessException(ErrorCode code, String reason, String message) {
    super(message);
    this.code = code;
    this.reason = reason;
  }

  /** 返回错误类型。 */
  public ErrorCode code() {
    return code;
  }

  /** 返回细分原因，可能为 null。 */
  public String reason() {
    return reason;
  }

  /** 输入校验失败。 */
  public static BusinessException validation(String message) {
    return new BusinessException(ErrorCode.VALIDATION, message);
  }

  /** 无权操作。 */
  public static BusinessException forbidden(String message) {
    return new BusinessException(ErrorCode.FORBIDDEN, message);
  }

  /** 数据不存在。 */
  public static BusinessException notFound(String message) {
    return new BusinessException(ErrorCode.NOT_FOUND, message);
  }

  /** 业务冲突，例如商品已被他人预约。 */
  public static BusinessException conflict(String message) {
    return new BusinessException(ErrorCode.CONFLICT, message);
  }

  /** 页面数据过期，需要刷新后重试。 */
  public static BusinessException stale(String message) {
    return new BusinessException(ErrorCode.STALE_STATE, message);
  }
}
