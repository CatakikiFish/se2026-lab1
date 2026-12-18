package com.campusmarket.api;

import com.campusmarket.model.AccountStatus;
import com.campusmarket.model.Role;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 按课程公共约定（实验五 OpenAPI v0.1）校验请求中的字段，不合规时一律返回 422。
 * 这些规则只属于 HTTP 接口，桌面端仍然使用自己的学号、手机号等格式要求。
 */
final class Rules {

  /** 金额上限：1000000 分，即 10000 元。 */
  static final long MAX_VALUE = 1_000_000L;

  private static final Pattern USERNAME = Pattern.compile("^[a-z][a-z0-9_.-]{2,31}$");
  private static final Pattern RESOURCE_ID = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$");
  private static final BigDecimal MAX = BigDecimal.valueOf(MAX_VALUE);

  private Rules() {
  }

  /** 对象只能包含 allowed 中的字段，否则返回 422。 */
  static void onlyFields(Map<String, Object> body, String... allowed) {
    Set<String> names = Set.of(allowed);
    for (String key : body.keySet()) {
      if (!names.contains(key)) {
        throw ApiException.invalid("不支持的字段：" + key);
      }
    }
  }

  /** 用户名：小写字母开头，3 ~ 32 个字符，其余为小写字母、数字或 _ . -。 */
  static String username(Object value) {
    String text = requireString(value, "username");
    if (!USERNAME.matcher(text).matches()) {
      throw ApiException.invalid("username 须为 3~32 个字符，以小写字母开头，只含小写字母、数字和 _ . -");
    }
    return text;
  }

  /** 密码：8 ~ 128 个 Unicode 字符，按原值保存，不去除空格。 */
  static String password(Object value) {
    String text = requireString(value, "password");
    int length = text.codePointCount(0, text.length());
    if (length < 8 || length > 128) {
      throw ApiException.invalid("password 须为 8~128 个字符");
    }
    return text;
  }

  /** 显示名：1 ~ 80 个 Unicode 字符，不能全是半角空格，不能含 ASCII 控制字符。 */
  static String displayName(Object value) {
    String text = requireString(value, "displayName");
    int length = text.codePointCount(0, text.length());
    if (length < 1 || length > 80) {
      throw ApiException.invalid("displayName 须为 1~80 个字符");
    }
    if (text.chars().allMatch(c -> c == ' ')) {
      throw ApiException.invalid("displayName 不能全是空格");
    }
    if (text.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
      throw ApiException.invalid("displayName 不能包含控制字符");
    }
    return text;
  }

  /** 角色：本项目支持 buyer（注册默认角色）和 admin（业务管理员）。 */
  static Role role(Object value) {
    String text = requireString(value, "role");
    return Role.fromApiName(text)
        .orElseThrow(() -> ApiException.invalid("本项目只支持 buyer 和 admin 两种角色"));
  }

  /** 账号状态：active 或 disabled。 */
  static AccountStatus status(Object value) {
    String text = requireString(value, "status");
    return AccountStatus.fromApiName(text)
        .orElseThrow(() -> ApiException.invalid("status 只能是 active 或 disabled"));
  }

  /**
   * 金额（分）：0 ~ 1000000 的整数。990 和 990.0 都表示 990 分，字符串、布尔值和 null 不接受。
   *
   * @param value 正文中的 value 字段，缺少时为 null
   * @return 金额（分）
   */
  static long value(Object value) {
    if (value == null) {
      throw ApiException.invalid("缺少 value 字段");
    }
    if (!(value instanceof BigDecimal number)) {
      throw ApiException.invalid("value 必须是数字，单位为分");
    }
    if (number.signum() < 0 || number.compareTo(MAX) > 0) {
      throw ApiException.invalid("value 须在 0 到 1000000 分之间");
    }
    if (number.signum() != 0 && number.stripTrailingZeros().scale() > 0) {
      throw ApiException.invalid("value 必须是整数，单位为分");
    }
    return number.signum() == 0 ? 0 : number.longValueExact();
  }

  /** 资源 ID 的通用格式，账号 ID 和记录 ID 都要满足。 */
  static boolean isResourceId(String text) {
    return text != null && RESOURCE_ID.matcher(text).matches();
  }

  private static String requireString(Object value, String field) {
    if (value == null) {
      throw ApiException.invalid("缺少 " + field + " 字段");
    }
    if (!(value instanceof String text)) {
      throw ApiException.invalid(field + " 必须是字符串");
    }
    if (!isWellFormed(text)) {
      throw ApiException.invalid(field + " 含有不成对的代理字符");
    }
    return text;
  }

  /** 字符串是否只由完整的 Unicode 标量组成（没有落单的 UTF-16 代理字符）。 */
  private static boolean isWellFormed(String text) {
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (Character.isHighSurrogate(c)) {
        if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(i + 1))) {
          return false;
        }
        i++;
      } else if (Character.isLowSurrogate(c)) {
        return false;
      }
    }
    return true;
  }
}
