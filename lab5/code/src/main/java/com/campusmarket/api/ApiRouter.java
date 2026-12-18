package com.campusmarket.api;

import com.campusmarket.AppContext;
import com.campusmarket.exception.BusinessException;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 按“方法 + 路径”把请求分派给账号接口和业务记录接口，并把各种异常统一转换为
 * {"code": ..., "message": ...} 形式的错误响应。
 */
final class ApiRouter implements HttpHandler {

  private static final Pattern ACCESS_PATH = Pattern.compile("^/v1/accounts/([^/]+)/access$");

  private final AccountApi accounts;
  private final ItemApi items;
  private final ReservationApi reservations;
  private final PrintStream log;

  ApiRouter(AppContext app, String bootstrapToken, PrintStream log) {
    this.accounts = new AccountApi(app.auth(), bootstrapToken);
    this.items = new ItemApi(app.items(), new Access(app.auth()));
    this.reservations = new ReservationApi(app.items(), app.reservations(),
        new Access(app.auth()));
    this.log = log;
  }

  @Override
  public void handle(HttpExchange exchange) throws IOException {
    long start = System.nanoTime();
    ApiRequest request = new ApiRequest(exchange);
    ApiResponse response;
    try {
      response = dispatch(request);
    } catch (ApiException e) {
      response = error(e.status(), e.code(), e.getMessage(), e.headers());
    } catch (BusinessException e) {
      response = fromBusiness(e);
    } catch (RuntimeException e) {
      e.printStackTrace(log);
      response = error(500, "INTERNAL_ERROR", "服务器内部错误", Map.of());
    }
    try {
      send(exchange, response, "HEAD".equals(request.method()));
    } finally {
      exchange.close();
      if (log != null) {
        log.printf("%s %s -> %d (%d ms)%n", request.method(), request.path(),
            response.status(), (System.nanoTime() - start) / 1_000_000);
      }
    }
  }

  private ApiResponse dispatch(ApiRequest request) {
    String method = request.method();
    switch (request.path()) {
      case "/v1/ready":
        return only(method, "GET", accounts::ready);
      case "/v1/bootstrap":
        return only(method, "POST", () -> accounts.bootstrap(request));
      case "/v1/auth/login":
        return only(method, "POST", () -> accounts.login(request));
      case "/v1/auth/logout":
        return only(method, "POST", () -> accounts.logout(request));
      case "/v1/me":
        return only(method, "GET", () -> accounts.me(request));
      case "/v1/accounts":
        return switch (method) {
          case "GET" -> accounts.list(request);
          case "POST" -> accounts.register(request);
          default -> throw ApiException.methodNotAllowed("GET, POST");
        };
      case "/v1/item":
        return switch (method) {
          case "GET" -> items.read(request);
          case "POST" -> items.create(request);
          case "PATCH" -> items.update(request);
          case "DELETE" -> items.delete(request);
          default -> throw ApiException.methodNotAllowed("GET, POST, PATCH, DELETE");
        };
      case "/v1/reservations":
        return only(method, "POST", () -> reservations.create(request));
      default:
        Matcher access = ACCESS_PATH.matcher(request.path());
        if (access.matches()) {
          String accountId = decodeSegment(access.group(1));
          return only(method, "PUT", () -> accounts.updateAccess(request, accountId));
        }
        throw ApiException.notFound("没有这个接口：" + request.path());
    }
  }

  private static ApiResponse only(String method, String allowed, Supplier<ApiResponse> action) {
    if (!allowed.equals(method)) {
      throw ApiException.methodNotAllowed(allowed);
    }
    return action.get();
  }

  /** 业务层异常按类型对应到状态码，细分原因（如 USERNAME_TAKEN）作为错误码。 */
  private static ApiResponse fromBusiness(BusinessException e) {
    return switch (e.code()) {
      case VALIDATION -> error(422, "INVALID_REQUEST", e.getMessage(), Map.of());
      case UNAUTHORIZED -> error(401, "UNAUTHENTICATED", e.getMessage(),
          Map.of("WWW-Authenticate", ApiException.BEARER_CHALLENGE));
      case FORBIDDEN -> error(403, "FORBIDDEN", e.getMessage(), Map.of());
      case NOT_FOUND -> error(404, "NOT_FOUND", e.getMessage(), Map.of());
      case CONFLICT, STALE_STATE -> error(409, e.reason() == null ? "CONFLICT" : e.reason(),
          e.getMessage(), Map.of());
    };
  }

  private static ApiResponse error(int status, String code, String message,
      Map<String, String> headers) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", code);
    body.put("message", message == null || message.isBlank() ? code : message);
    return new ApiResponse(status, body, headers);
  }

  private static void send(HttpExchange exchange, ApiResponse response, boolean head)
      throws IOException {
    Headers headers = exchange.getResponseHeaders();
    response.headers().forEach(headers::set);
    if (response.body() == null || head) {
      // 204 和 HEAD 请求都不带正文；204 也不带 Content-Length
      exchange.sendResponseHeaders(response.status(), -1);
      return;
    }
    byte[] bytes = Json.write(response.body()).getBytes(StandardCharsets.UTF_8);
    headers.set("Content-Type", "application/json; charset=utf-8");
    exchange.sendResponseHeaders(response.status(), bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  private static String decodeSegment(String segment) {
    try {
      // 路径中的 + 不表示空格，先转义再按 UTF-8 解码百分号编码
      return URLDecoder.decode(segment.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      return segment;
    }
  }
}
