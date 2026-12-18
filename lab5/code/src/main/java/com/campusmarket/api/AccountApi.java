package com.campusmarket.api;

import com.campusmarket.exception.BusinessException;
import com.campusmarket.exception.DataAccessException;
import com.campusmarket.exception.ErrorCode;
import com.campusmarket.model.AccountStatus;
import com.campusmarket.model.Role;
import com.campusmarket.model.User;
import com.campusmarket.service.AuthService;
import com.campusmarket.service.Session;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 账号相关的 8 个公共接口。每个方法只负责“从 HTTP 请求取参数、校验格式、把结果转成 JSON”，
 * 业务规则都交给桌面端也在使用的 {@link AuthService}。
 */
final class AccountApi {

  /** 本项目在课程公共约定中的标识：二手交易。 */
  static final String PROJECT = "market";

  private static final Pattern ACCOUNT_ID = Pattern.compile("^u([1-9][0-9]{0,17})$");

  private final AuthService auth;
  private final Access access;
  private final byte[] bootstrapToken;

  /**
   * 创建账号接口。
   *
   * @param bootstrapToken 环境变量 COURSE_BOOTSTRAP_TOKEN 的值；未配置时为 null，此时初始化总是返回 401
   */
  AccountApi(AuthService auth, String bootstrapToken) {
    this.auth = auth;
    this.access = new Access(auth);
    this.bootstrapToken = bootstrapToken == null || bootstrapToken.isBlank()
        ? null : bootstrapToken.getBytes(StandardCharsets.UTF_8);
  }

  /** GET /v1/ready。 */
  ApiResponse ready() {
    boolean initialized;
    try {
      initialized = auth.isInitialized();
    } catch (DataAccessException e) {
      throw ApiException.notReady("数据库暂时不可用");
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("ready", true);
    body.put("contract", "common-v1");
    body.put("project", PROJECT);
    body.put("initialized", initialized);
    return ApiResponse.of(200, body);
  }

  /** POST /v1/bootstrap：先核对初始化令牌，再解析正文。 */
  ApiResponse bootstrap(ApiRequest request) {
    String token = request.bearerToken();
    if (bootstrapToken == null || token == null
        || !MessageDigest.isEqual(bootstrapToken, token.getBytes(StandardCharsets.UTF_8))) {
      throw ApiException.unauthenticated("缺少或错误的初始化令牌");
    }
    Map<String, Object> body = request.jsonObject();
    Rules.onlyFields(body, "username", "password");
    String username = Rules.username(body.get("username"));
    String password = Rules.password(body.get("password"));
    return ApiResponse.of(201, view(auth.bootstrap(username, password)));
  }

  /** POST /v1/accounts：注册普通账号，角色固定为 buyer，正文不能自带 role 或 status。 */
  ApiResponse register(ApiRequest request) {
    Map<String, Object> body = request.jsonObject();
    Rules.onlyFields(body, "username", "password", "displayName");
    String username = Rules.username(body.get("username"));
    String password = Rules.password(body.get("password"));
    String displayName = body.containsKey("displayName")
        ? Rules.displayName(body.get("displayName")) : null;
    return ApiResponse.of(201, view(auth.registerAccount(username, password, displayName)));
  }

  /** POST /v1/auth/login：每次成功登录签发一个新令牌。 */
  ApiResponse login(ApiRequest request) {
    Map<String, Object> body = request.jsonObject();
    Rules.onlyFields(body, "username", "password");
    String username = Rules.username(body.get("username"));
    String password = Rules.password(body.get("password"));
    Session session;
    try {
      session = auth.openSession(username, password);
    } catch (BusinessException e) {
      if (e.code() == ErrorCode.UNAUTHORIZED) {
        throw ApiException.invalidCredentials("用户名或密码错误，或账号已停用");
      }
      throw e;
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("accessToken", session.token());
    result.put("tokenType", "Bearer");
    result.put("user", view(session.user()));
    return new ApiResponse(200, result, Map.of("Cache-Control", "no-store"));
  }

  /** POST /v1/auth/logout：只撤销本次请求使用的令牌。 */
  ApiResponse logout(ApiRequest request) {
    access.caller(request);
    auth.logout(request.bearerToken());
    return ApiResponse.noContent();
  }

  /** GET /v1/me。 */
  ApiResponse me(ApiRequest request) {
    return ApiResponse.of(200, view(access.caller(request)));
  }

  /** GET /v1/accounts：仅业务管理员，按 ID 的 ASCII 顺序列出全部账号。 */
  ApiResponse list(ApiRequest request) {
    User admin = access.admin(request);
    List<Map<String, Object>> items = auth.listAccounts(admin).stream()
        .map(AccountApi::view)
        .sorted(Comparator.comparing(row -> (String) row.get("id")))
        .toList();
    return ApiResponse.of(200, Map.of("items", items));
  }

  /**
   * PUT /v1/accounts/{accountId}/access：依次检查令牌（401）、管理员身份（403）、
   * 是否在改本人或初始管理员（403），然后才校验正文（400/415/422）和目标是否存在（404）。
   */
  ApiResponse updateAccess(ApiRequest request, String accountId) {
    User admin = access.admin(request);
    Long targetId = parseAccountId(accountId);
    if (targetId != null) {
      auth.requireManageable(admin, targetId);
    }
    Map<String, Object> body = request.jsonObject();
    Rules.onlyFields(body, "role", "status");
    Role role = Rules.role(body.get("role"));
    AccountStatus status = Rules.status(body.get("status"));
    if (!Rules.isResourceId(accountId)) {
      throw ApiException.invalid("accountId 格式不正确");
    }
    if (targetId == null) {
      throw ApiException.notFound("账号不存在");
    }
    return ApiResponse.of(200, view(auth.updateAccess(admin, targetId, role, status)));
  }

  /** 账号对外只公开这五个字段，密码哈希和联系方式不出现在响应里。 */
  static Map<String, Object> view(User user) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", "u" + user.id());
    view.put("username", user.account());
    view.put("displayName", user.nickname());
    view.put("role", user.role().apiName());
    view.put("status", user.status().apiName());
    return view;
  }

  /** 把 u17 这样的账号 ID 换成数据库编号，不是本服务生成的格式时返回 null。 */
  private static Long parseAccountId(String accountId) {
    Matcher matcher = ACCOUNT_ID.matcher(accountId == null ? "" : accountId);
    return matcher.matches() ? Long.valueOf(matcher.group(1)) : null;
  }
}
