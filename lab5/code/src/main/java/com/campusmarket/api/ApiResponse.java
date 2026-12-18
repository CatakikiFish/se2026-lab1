package com.campusmarket.api;

import java.util.Map;

/**
 * 处理结果：状态码、JSON 正文（204 时为 null）和额外的响应头。
 *
 * @param status HTTP 状态码
 * @param body 正文，由 {@link Json#write(Object)} 输出
 * @param headers 额外的响应头
 */
record ApiResponse(int status, Object body, Map<String, String> headers) {

  ApiResponse {
    headers = Map.copyOf(headers);
  }

  static ApiResponse of(int status, Object body) {
    return new ApiResponse(status, body, Map.of());
  }

  static ApiResponse noContent() {
    return new ApiResponse(204, null, Map.of());
  }
}
