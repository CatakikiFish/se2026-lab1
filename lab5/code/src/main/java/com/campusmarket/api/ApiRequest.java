package com.campusmarket.api;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 对一次 HTTP 请求的只读封装：方法、路径、Bearer 令牌、查询参数和 JSON 正文。
 */
final class ApiRequest {

  /** 请求正文上限 1 MiB，本项目所有请求正文都远小于这个值。 */
  static final int MAX_BODY_BYTES = 1 << 20;

  private static final Pattern BEARER =
      Pattern.compile("^[Bb][Ee][Aa][Rr][Ee][Rr] +([A-Za-z0-9._~+/-]+=*) *$");
  private static final Pattern CHARSET =
      Pattern.compile("^charset=\"?([A-Za-z0-9_-]+)\"?$", Pattern.CASE_INSENSITIVE);

  private final HttpExchange exchange;

  ApiRequest(HttpExchange exchange) {
    this.exchange = exchange;
  }

  String method() {
    return exchange.getRequestMethod();
  }

  /** 未解码的路径，例如 /v1/accounts/u2/access。 */
  String path() {
    return exchange.getRequestURI().getRawPath();
  }

  /**
   * 读取只出现一次的请求头。
   *
   * @return 请求头的值；没有该请求头时为 null
   * @throws ApiException 同名请求头出现多次时（422）
   */
  String header(String name) {
    List<String> values = exchange.getRequestHeaders().get(name);
    if (values == null || values.isEmpty()) {
      return null;
    }
    if (values.size() > 1) {
      throw ApiException.invalid("请求头 " + name + " 重复出现");
    }
    return values.get(0);
  }

  /**
   * Authorization 请求头中的 Bearer 令牌。缺少、重复或格式不对时返回 null。
   *
   * @return 令牌或 null
   */
  String bearerToken() {
    List<String> values = exchange.getRequestHeaders().get("Authorization");
    if (values == null || values.size() != 1) {
      return null;
    }
    Matcher matcher = BEARER.matcher(values.get(0));
    return matcher.matches() ? matcher.group(1) : null;
  }

  /**
   * 解析查询参数，只允许出现 allowed 中的名字，每个名字最多一次。
   *
   * @param allowed 允许的参数名
   * @return 参数名到取值的映射
   * @throws ApiException 出现未知参数、重复参数或编码错误时（422）
   */
  Map<String, String> query(Set<String> allowed) {
    Map<String, String> params = new LinkedHashMap<>();
    String raw = exchange.getRequestURI().getRawQuery();
    if (raw == null || raw.isEmpty()) {
      return params;
    }
    for (String part : raw.split("&", -1)) {
      if (part.isEmpty()) {
        continue;
      }
      int eq = part.indexOf('=');
      String name = decode(eq < 0 ? part : part.substring(0, eq));
      String value = eq < 0 ? "" : decode(part.substring(eq + 1));
      if (!allowed.contains(name)) {
        throw ApiException.invalid("不支持的查询参数：" + name);
      }
      if (params.putIfAbsent(name, value) != null) {
        throw ApiException.invalid("查询参数 " + name + " 重复出现");
      }
    }
    return params;
  }

  /**
   * 读取并解析 JSON 对象正文。依次检查媒体类型（415）、大小（413）、语法（400）
   * 和顶层类型（422）。
   *
   * @return 正文中的 JSON 对象
   */
  Map<String, Object> jsonObject() {
    checkMediaType();
    Object value;
    try {
      value = Json.parse(readBody());
    } catch (Json.SyntaxException e) {
      throw ApiException.invalidJson("请求正文不是合法的 JSON：" + e.getMessage());
    }
    if (!(value instanceof Map<?, ?> map)) {
      throw ApiException.invalid("请求正文必须是 JSON 对象");
    }
    @SuppressWarnings("unchecked")
    Map<String, Object> object = (Map<String, Object>) map;
    return object;
  }

  private void checkMediaType() {
    List<String> values = exchange.getRequestHeaders().get("Content-Type");
    if (values == null || values.size() != 1) {
      throw ApiException.unsupportedMediaType();
    }
    String[] parts = values.get(0).split(";");
    if (!parts[0].trim().toLowerCase(Locale.ROOT).equals("application/json")) {
      throw ApiException.unsupportedMediaType();
    }
    for (int i = 1; i < parts.length; i++) {
      String param = parts[i].trim();
      if (param.isEmpty()) {
        continue;
      }
      Matcher charset = CHARSET.matcher(param);
      if (charset.matches() && !charset.group(1).equalsIgnoreCase("utf-8")) {
        throw ApiException.unsupportedMediaType();
      }
    }
  }

  private byte[] readBody() {
    try (InputStream in = exchange.getRequestBody()) {
      byte[] body = in.readNBytes(MAX_BODY_BYTES + 1);
      if (body.length > MAX_BODY_BYTES) {
        throw ApiException.payloadTooLarge("请求正文不能超过 1 MiB");
      }
      return body;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String decode(String text) {
    try {
      return URLDecoder.decode(text, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      throw ApiException.invalid("查询参数的百分号编码不正确");
    }
  }
}
