package com.campusmarket.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * HTTP 接口的端到端测试：启动真实的 HTTP 服务（随机端口、内存数据库），
 * 用 JDK 的 HttpClient 按实验五的公共约定逐项检查状态码、错误码和响应正文。
 */
class ApiServerTest {

  private static final String BOOT = "test-bootstrap-token-0123456789abcdefghijklm";
  private static final String ADMIN_PASSWORD = "Admin pass 🚀 2026";
  private static final String PASSWORD = "buyer pass 2026";
  private static final String JSON = "application/json";

  private final HttpClient client = HttpClient.newBuilder()
      .version(HttpClient.Version.HTTP_1_1).build();
  private ApiServer server;

  @BeforeEach
  void start() throws IOException {
    server = ApiServer.start("jdbc:sqlite::memory:", 0, BOOT, null);
  }

  @AfterEach
  void stop() {
    server.close();
  }

  // ---------- 就绪与初始化 ----------

  @Test
  void readyReportsProjectAndInitialization() throws Exception {
    Reply ready = call("GET", "/v1/ready", null, null);
    assertEquals(200, ready.status);
    assertEquals(Map.of("ready", true, "contract", "common-v1", "project", "market",
        "initialized", false), ready.json());
    bootstrap();
    assertEquals(true, call("GET", "/v1/ready", null, null).json().get("initialized"));
  }

  @Test
  void bootstrapChecksTokenBeforeBody() throws Exception {
    Reply missing = call("POST", "/v1/bootstrap", null, "{broken");
    assertError(missing, 401, "UNAUTHENTICATED");
    assertEquals("Bearer", missing.header("WWW-Authenticate"));
    assertError(call("POST", "/v1/bootstrap", "wrong-token-xxxxxxxxxxxxxxxx", adminBody()),
        401, "UNAUTHENTICATED");
    assertError(call("POST", "/v1/bootstrap", BOOT, "{broken"), 400, "INVALID_JSON");
    assertError(call("POST", "/v1/bootstrap", BOOT,
        "{\"username\":\"boss\",\"password\":\"abcdefgh\",\"x\":1}"), 422, "INVALID_REQUEST");
    Reply created = call("POST", "/v1/bootstrap", BOOT, adminBody());
    assertEquals(201, created.status);
    assertEquals(Map.of("id", created.json().get("id"), "username", "course_admin",
        "displayName", "课程业务管理员", "role", "admin", "status", "active"), created.json());
    assertError(call("POST", "/v1/bootstrap", BOOT, adminBody()), 409, "ALREADY_INITIALIZED");
  }

  @Test
  void concurrentBootstrapCreatesExactlyOneAdmin() throws Exception {
    List<Integer> statuses = concurrently(5,
        () -> call("POST", "/v1/bootstrap", BOOT, adminBody()).status);
    assertEquals(List.of(201, 409, 409, 409, 409), statuses.stream().sorted().toList());
  }

  @Test
  void bootstrapTokenCannotBeUsedToLogIn() throws Exception {
    bootstrap();
    assertError(call("GET", "/v1/me", BOOT, null), 401, "UNAUTHENTICATED");
  }

  // ---------- 注册、登录、身份与登出 ----------

  @Test
  void registerBeforeInitializationIsRejected() throws Exception {
    assertError(register("trial_buyer", null), 409, "NOT_INITIALIZED");
  }

  @Test
  void registerLoginMeAndLogout() throws Exception {
    bootstrap();
    Reply created = register("trial_buyer", "测试买家");
    assertEquals(201, created.status);
    Map<String, Object> account = created.json();
    assertEquals("buyer", account.get("role"));
    assertEquals("active", account.get("status"));
    assertEquals("测试买家", account.get("displayName"));
    assertError(register("trial_buyer", null), 409, "USERNAME_TAKEN");

    Reply login = login("trial_buyer", PASSWORD);
    assertEquals(200, login.status);
    assertEquals("Bearer", login.json().get("tokenType"));
    assertEquals(account, login.json().get("user"));
    String token = (String) login.json().get("accessToken");
    String other = (String) login("trial_buyer", PASSWORD).json().get("accessToken");
    assertNotEquals(token, other);
    assertEquals(account, call("GET", "/v1/me", token, null).json());

    Reply logout = call("POST", "/v1/auth/logout", token, null);
    assertEquals(204, logout.status);
    assertEquals("", logout.body);
    assertFalse(logout.headers.map().containsKey("content-length"));
    assertError(call("GET", "/v1/me", token, null), 401, "UNAUTHENTICATED");
    assertError(call("POST", "/v1/auth/logout", token, null), 401, "UNAUTHENTICATED");
    assertEquals(200, call("GET", "/v1/me", other, null).status);
  }

  @Test
  void registerRejectsRoleStatusAndMalformedFields() throws Exception {
    bootstrap();
    assertError(post("/v1/accounts", null,
        "{\"username\":\"alice\",\"password\":\"abcdefgh\",\"role\":\"admin\"}"), 422,
        "INVALID_REQUEST");
    assertError(post("/v1/accounts", null,
        "{\"username\":\"alice\",\"password\":\"abcdefgh\",\"status\":\"active\"}"), 422,
        "INVALID_REQUEST");
    assertError(post("/v1/accounts", null, "{\"username\":\"Alice\",\"password\":\"abcdefgh\"}"),
        422, "INVALID_REQUEST");
    assertError(post("/v1/accounts", null, "{\"username\":\"alice\",\"password\":\"short\"}"),
        422, "INVALID_REQUEST");
    assertError(post("/v1/accounts", null,
        "{\"username\":\"alice\",\"password\":\"abcdefgh\",\"displayName\":\"   \"}"), 422,
        "INVALID_REQUEST");
    assertError(post("/v1/accounts", null, "[]"), 422, "INVALID_REQUEST");
    assertError(post("/v1/accounts", null,
        "{\"username\":\"alice\",\"username\":\"bob\",\"password\":\"abcdefgh\"}"), 400,
        "INVALID_JSON");
    assertError(send("POST", "/v1/accounts", null, "text/plain",
        "{\"username\":\"alice\",\"password\":\"abcdefgh\"}"), 415, "UNSUPPORTED_MEDIA_TYPE");
  }

  @Test
  void loginFailuresUseOneErrorWithChallenge() throws Exception {
    bootstrap();
    Reply wrong = login("course_admin", ADMIN_PASSWORD + "x");
    assertError(wrong, 401, "INVALID_CREDENTIALS");
    assertFalse(wrong.header("WWW-Authenticate").isBlank());
    assertError(login("nobody", ADMIN_PASSWORD), 401, "INVALID_CREDENTIALS");
    assertError(login("B", ADMIN_PASSWORD), 422, "INVALID_REQUEST");
  }

  @Test
  void concurrentRegistrationOfOneUsernameSucceedsOnce() throws Exception {
    bootstrap();
    List<Integer> statuses = concurrently(4, () -> register("same_name", null).status);
    assertEquals(List.of(201, 409, 409, 409), statuses.stream().sorted().toList());
  }

  // ---------- 账号列表与权限 ----------

  @Test
  void listAccountsChecksTokenThenRole() throws Exception {
    final String admin = bootstrapAndLogin();
    register("trial_buyer", null);
    String buyer = token("trial_buyer");
    assertError(call("GET", "/v1/accounts", null, null), 401, "UNAUTHENTICATED");
    assertError(call("GET", "/v1/accounts", buyer, null), 403, "FORBIDDEN");
    Reply list = call("GET", "/v1/accounts", admin, null);
    assertEquals(200, list.status);
    List<?> items = (List<?>) list.json().get("items");
    assertEquals(2, items.size());
    List<String> ids = items.stream().map(row -> (String) ((Map<?, ?>) row).get("id")).toList();
    assertEquals(ids.stream().sorted().toList(), ids);
  }

  @Test
  void accessUpdateFollowsCheckOrder() throws Exception {
    final String admin = bootstrapAndLogin();
    final String adminId = (String) call("GET", "/v1/me", admin, null).json().get("id");
    final String buyerId = (String) register("trial_buyer", null).json().get("id");
    final String buyer = token("trial_buyer");
    String path = "/v1/accounts/" + buyerId + "/access";
    assertError(put(path, null, "{bad"), 401, "UNAUTHENTICATED");
    assertError(put(path, buyer, "{bad"), 403, "FORBIDDEN");
    assertError(put("/v1/accounts/" + adminId + "/access", admin, "{bad"), 403, "FORBIDDEN");
    assertError(put(path, admin, "{bad"), 400, "INVALID_JSON");
    assertError(put(path, admin, "{\"role\":\"seller\",\"status\":\"active\"}"), 422,
        "INVALID_REQUEST");
    assertError(put(path, admin, "{\"role\":\"buyer\"}"), 422, "INVALID_REQUEST");
    assertError(put("/v1/accounts/u999/access", admin,
        "{\"role\":\"buyer\",\"status\":\"active\"}"), 404, "NOT_FOUND");
  }

  @Test
  void grantingAdminRevokesTokensButSameValuesDoNot() throws Exception {
    final String admin = bootstrapAndLogin();
    final String buyerId = (String) register("trial_buyer", null).json().get("id");
    String buyer = token("trial_buyer");
    String path = "/v1/accounts/" + buyerId + "/access";
    assertEquals(200, put(path, admin, "{\"role\":\"buyer\",\"status\":\"active\"}").status);
    assertEquals(200, call("GET", "/v1/me", buyer, null).status);
    Reply granted = put(path, admin, "{\"role\":\"admin\",\"status\":\"active\"}");
    assertEquals("admin", granted.json().get("role"));
    assertError(call("GET", "/v1/me", buyer, null), 401, "UNAUTHENTICATED");
    String promoted = token("trial_buyer");
    assertEquals(200, call("GET", "/v1/accounts", promoted, null).status);
    String adminId = (String) call("GET", "/v1/me", admin, null).json().get("id");
    assertError(put("/v1/accounts/" + adminId + "/access", promoted,
        "{\"role\":\"buyer\",\"status\":\"active\"}"), 403, "FORBIDDEN");
  }

  @Test
  void disabledAccountsCannotLoginButKeepTheirUsername() throws Exception {
    final String admin = bootstrapAndLogin();
    final String buyerId = (String) register("trial_buyer", null).json().get("id");
    String buyer = token("trial_buyer");
    put("/v1/accounts/" + buyerId + "/access", admin,
        "{\"role\":\"buyer\",\"status\":\"disabled\"}");
    assertError(call("GET", "/v1/me", buyer, null), 401, "UNAUTHENTICATED");
    assertError(login("trial_buyer", PASSWORD), 401, "INVALID_CREDENTIALS");
    assertError(register("trial_buyer", null), 409, "USERNAME_TAKEN");
  }

  // ---------- 业务记录 /v1/item ----------

  @Test
  void itemLifecycleMatchesPublicExample() throws Exception {
    final String admin = bootstrapAndLogin();
    register("trial_buyer", null);
    final String buyer = token("trial_buyer");
    String first = (String) post("/v1/item", admin, "{\"value\":990}").json().get("id");
    String second = (String) post("/v1/item", admin, "{\"value\":990}").json().get("id");
    assertNotEquals(first, second);
    Reply list = call("GET", "/v1/item", buyer, null);
    assertEquals(2, ((List<?>) list.json().get("items")).size());

    assertError(patch("/v1/item?id=" + first, buyer, "{\"value\":1200}"), 403, "FORBIDDEN");
    assertEquals(Map.of("id", first, "value", 990L), getItem(buyer, first).json());
    assertEquals(Map.of("id", first, "value", 1200L),
        patch("/v1/item?id=" + first, admin, "{\"value\":1200}").json());
    assertEquals(Map.of("id", second, "value", 990L), getItem(buyer, second).json());

    Reply deleted = call("DELETE", "/v1/item?id=" + second, admin, null);
    assertEquals(204, deleted.status);
    assertEquals("", deleted.body);
    assertError(getItem(admin, second), 404, "NOT_FOUND");
    assertError(patch("/v1/item?id=" + second, admin, "{\"value\":1}"), 404, "NOT_FOUND");
    assertError(call("DELETE", "/v1/item?id=" + second, admin, null), 404, "NOT_FOUND");
    assertEquals(List.of(Map.of("id", first, "value", 1200L)),
        call("GET", "/v1/item", buyer, null).json().get("items"));
  }

  @Test
  void itemPermissionsComeBeforeValidation() throws Exception {
    bootstrap();
    register("trial_buyer", null);
    String buyer = token("trial_buyer");
    assertError(call("GET", "/v1/item", null, null), 401, "UNAUTHENTICATED");
    assertError(post("/v1/item", buyer, "{broken"), 403, "FORBIDDEN");
    assertError(call("DELETE", "/v1/item", buyer, null), 403, "FORBIDDEN");
  }

  @Test
  void itemValueValidation() throws Exception {
    String admin = bootstrapAndLogin();
    for (String bad : List.of("{}", "{\"value\":9.9}", "{\"value\":1000001}",
        "{\"value\":\"990\"}", "{\"value\":true}", "{\"value\":null}", "{\"value\":-1}",
        "{\"value\":1e400}", "{\"value\":1,\"note\":\"x\"}")) {
      assertError(post("/v1/item", admin, bad), 422, "INVALID_REQUEST");
    }
    assertError(post("/v1/item", admin, "{\"value\":NaN}"), 400, "INVALID_JSON");
    for (String good : List.of("{\"value\":0}", "{\"value\":990.0}", "{\"value\":1e6}")) {
      assertEquals(201, post("/v1/item", admin, good).status, good);
    }
  }

  @Test
  void itemQueryParametersAreStrict() throws Exception {
    String admin = bootstrapAndLogin();
    String id = (String) post("/v1/item", admin, "{\"value\":990}").json().get("id");
    assertError(call("GET", "/v1/item?id=" + id + "&id=" + id, admin, null), 422,
        "INVALID_REQUEST");
    assertError(call("GET", "/v1/item?id=" + id + "&page=1", admin, null), 422,
        "INVALID_REQUEST");
    assertError(call("GET", "/v1/item?id=", admin, null), 422, "INVALID_REQUEST");
    assertError(post("/v1/item?id=" + id, admin, "{\"value\":1}"), 422, "INVALID_REQUEST");
    assertError(patch("/v1/item", admin, "{\"value\":1}"), 422, "INVALID_REQUEST");
    assertError(call("GET", "/v1/item?id=I999", admin, null), 404, "NOT_FOUND");
    assertError(call("GET", "/v1/item?id=I0" + id.substring(1), admin, null), 404, "NOT_FOUND");
  }

  // ---------- 自选业务动作：买家预约商品 ----------

  @Test
  void buyerReservesItemOnceAndOthersSeeConflict() throws Exception {
    final String admin = bootstrapAndLogin();
    register("first_buyer", null);
    register("second_buyer", null);
    final String first = token("first_buyer");
    final String second = token("second_buyer");
    String itemId = (String) post("/v1/item", admin, "{\"value\":990}").json().get("id");
    String body = "{\"itemId\":\"" + itemId + "\"}";

    assertError(post("/v1/reservations", null, body), 401, "UNAUTHENTICATED");
    assertError(post("/v1/reservations", admin, body), 403, "FORBIDDEN");
    assertError(post("/v1/reservations", first, "{\"itemId\":7}"), 422, "INVALID_REQUEST");
    assertError(post("/v1/reservations", first, "{\"itemId\":\"I999\"}"), 404, "NOT_FOUND");

    Reply created = reserve(first, body, "order-1");
    assertEquals(201, created.status);
    assertEquals(itemId, created.json().get("itemId"));
    assertEquals("waiting", created.json().get("status"));
    assertEquals(990L, created.json().get("value"));
    // 截止时间带时区偏移，能按 ISO 8601 解析
    java.time.OffsetDateTime.parse((String) created.json().get("expiresAt"));
    Reply resent = reserve(first, body, "order-1");
    assertEquals(201, resent.status);
    assertEquals(created.json().get("id"), resent.json().get("id"));
    assertError(reserve(second, body, "order-1"), 409, "ITEM_UNAVAILABLE");
  }

  private Reply reserve(String token, String body, String key) throws Exception {
    HttpRequest request = HttpRequest.newBuilder(
            URI.create("http://127.0.0.1:" + server.port() + "/v1/reservations"))
        .header("Authorization", "Bearer " + token)
        .header("Content-Type", JSON)
        .header("Idempotency-Key", key)
        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
        .build();
    HttpResponse<String> response = client.send(request,
        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    return new Reply(response.statusCode(), response.body(), response.headers());
  }

  @Test
  void unknownPathsAndMethods() throws Exception {
    assertError(call("GET", "/v1/nothing", null, null), 404, "NOT_FOUND");
    Reply wrong = call("DELETE", "/v1/ready", null, null);
    assertError(wrong, 405, "METHOD_NOT_ALLOWED");
    assertEquals("GET", wrong.header("Allow"));
  }

  // ---------- 同一数据文件重启 ----------

  @Test
  void dataSurvivesRestartOnTheSameFile(@TempDir Path dir) throws Exception {
    server.close();
    String url = "jdbc:sqlite:" + dir.resolve("market.db");
    server = ApiServer.start(url, 0, BOOT, null);
    String admin = bootstrapAndLogin();
    String kept = (String) post("/v1/item", admin, "{\"value\":990}").json().get("id");
    String gone = (String) post("/v1/item", admin, "{\"value\":350}").json().get("id");
    patch("/v1/item?id=" + kept, admin, "{\"value\":1200}");
    call("DELETE", "/v1/item?id=" + gone, admin, null);
    server.close();

    server = ApiServer.start(url, 0, BOOT, null);
    assertEquals(true, call("GET", "/v1/ready", null, null).json().get("initialized"));
    assertError(call("GET", "/v1/me", admin, null), 401, "UNAUTHENTICATED");
    assertError(call("POST", "/v1/bootstrap", BOOT, adminBody()), 409, "ALREADY_INITIALIZED");
    String again = token("course_admin", ADMIN_PASSWORD);
    assertEquals(List.of(Map.of("id", kept, "value", 1200L)),
        call("GET", "/v1/item", again, null).json().get("items"));
    String next = (String) post("/v1/item", again, "{\"value\":1}").json().get("id");
    assertTrue(Long.parseLong(next.substring(1)) > Long.parseLong(gone.substring(1)));
  }

  // ---------- 辅助方法 ----------

  private static String adminBody() {
    return "{\"username\":\"course_admin\",\"password\":\"" + ADMIN_PASSWORD + "\"}";
  }

  private void bootstrap() throws Exception {
    assertEquals(201, call("POST", "/v1/bootstrap", BOOT, adminBody()).status);
  }

  private String bootstrapAndLogin() throws Exception {
    bootstrap();
    return token("course_admin", ADMIN_PASSWORD);
  }

  private Reply register(String username, String displayName) throws Exception {
    String display = displayName == null ? "" : ",\"displayName\":\"" + displayName + "\"";
    return post("/v1/accounts", null,
        "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"" + display + "}");
  }

  private Reply login(String username, String password) throws Exception {
    return post("/v1/auth/login", null,
        "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
  }

  private String token(String username) throws Exception {
    return token(username, PASSWORD);
  }

  private String token(String username, String password) throws Exception {
    Reply reply = login(username, password);
    assertEquals(200, reply.status, reply.body);
    return (String) reply.json().get("accessToken");
  }

  private Reply getItem(String token, String id) throws Exception {
    return call("GET", "/v1/item?id=" + id, token, null);
  }

  private Reply post(String path, String token, String body) throws Exception {
    return call("POST", path, token, body);
  }

  private Reply put(String path, String token, String body) throws Exception {
    return call("PUT", path, token, body);
  }

  private Reply patch(String path, String token, String body) throws Exception {
    return call("PATCH", path, token, body);
  }

  private Reply call(String method, String path, String token, String body) throws Exception {
    return send(method, path, token, body == null ? null : JSON, body);
  }

  private Reply send(String method, String path, String token, String contentType,
      String body) throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(
        URI.create("http://127.0.0.1:" + server.port() + path));
    if (token != null) {
      builder.header("Authorization", "Bearer " + token);
    }
    if (contentType != null) {
      builder.header("Content-Type", contentType);
    }
    builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
        : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
    HttpResponse<String> response = client.send(builder.build(),
        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    return new Reply(response.statusCode(), response.body(), response.headers());
  }

  private static void assertError(Reply reply, int status, String code) throws Exception {
    assertEquals(status, reply.status, reply.body);
    assertEquals(code, reply.json().get("code"), reply.body);
    assertFalse(((String) reply.json().get("message")).isBlank());
  }

  private static List<Integer> concurrently(int n, Callable<Integer> task) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(n);
    try {
      List<Future<Integer>> futures = new ArrayList<>();
      for (int i = 0; i < n; i++) {
        futures.add(pool.submit(task));
      }
      List<Integer> results = new ArrayList<>();
      for (Future<Integer> future : futures) {
        results.add(future.get());
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }

  /** 一次响应。 */
  private record Reply(int status, String body, HttpHeaders headers) {

    @SuppressWarnings("unchecked")
    Map<String, Object> json() throws Json.SyntaxException {
      Object value = Json.parse(body.getBytes(StandardCharsets.UTF_8));
      return (Map<String, Object>) normalize(value);
    }

    String header(String name) {
      return headers.firstValue(name).orElse("");
    }

    /** 把解析出的 BigDecimal 换成 Long、Json.NULL 换成 null，便于和期望值比较。 */
    private static Object normalize(Object value) {
      if (value instanceof BigDecimal number) {
        return number.longValueExact();
      }
      if (value instanceof Map<?, ?> map) {
        Map<String, Object> copy = new LinkedHashMap<>();
        map.forEach((k, v) -> copy.put((String) k, normalize(v)));
        return copy;
      }
      if (value instanceof List<?> list) {
        return list.stream().map(Reply::normalize).toList();
      }
      return value == Json.NULL ? null : value;
    }
  }
}
