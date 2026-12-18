package com.campusmarket.api;

import java.util.Map;

/**
 * HTTP 入口自身发现的错误，直接对应一个状态码和公共约定中的错误码。
 */
final class ApiException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** 受保护接口的鉴权挑战。 */
  static final String BEARER_CHALLENGE = "Bearer";

  /** 登录接口的鉴权挑战：用 JSON 正文提交账号密码。 */
  static final String LOGIN_CHALLENGE = "CourseLogin realm=\"common-v1\"";

  private final int status;
  private final String code;
  private final transient Map<String, String> headers;

  ApiException(int status, String code, String message) {
    this(status, code, message, Map.of());
  }

  ApiException(int status, String code, String message, Map<String, String> headers) {
    super(message);
    this.status = status;
    this.code = code;
    this.headers = Map.copyOf(headers);
  }

  int status() {
    return status;
  }

  String code() {
    return code;
  }

  Map<String, String> headers() {
    return headers;
  }

  static ApiException invalidJson(String message) {
    return new ApiException(400, "INVALID_JSON", message);
  }

  static ApiException unauthenticated(String message) {
    return new ApiException(401, "UNAUTHENTICATED", message,
        Map.of("WWW-Authenticate", BEARER_CHALLENGE));
  }

  static ApiException invalidCredentials(String message) {
    return new ApiException(401, "INVALID_CREDENTIALS", message,
        Map.of("WWW-Authenticate", LOGIN_CHALLENGE));
  }

  static ApiException forbidden(String message) {
    return new ApiException(403, "FORBIDDEN", message);
  }

  static ApiException notFound(String message) {
    return new ApiException(404, "NOT_FOUND", message);
  }

  static ApiException methodNotAllowed(String allow) {
    return new ApiException(405, "METHOD_NOT_ALLOWED", "该路径只支持 " + allow + " 请求",
        Map.of("Allow", allow));
  }

  static ApiException conflict(String code, String message) {
    return new ApiException(409, code, message);
  }

  static ApiException payloadTooLarge(String message) {
    return new ApiException(413, "PAYLOAD_TOO_LARGE", message);
  }

  static ApiException unsupportedMediaType() {
    return new ApiException(415, "UNSUPPORTED_MEDIA_TYPE", "请求正文须为 UTF-8 编码的 application/json");
  }

  static ApiException invalid(String message) {
    return new ApiException(422, "INVALID_REQUEST", message);
  }

  static ApiException notReady(String message) {
    return new ApiException(503, "NOT_READY", message);
  }
}
