package com.campusmarket.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * 账号状态（实验五新增）。停用的账号不能登录，已签发的令牌立即失效，但仍占用用户名。
 */
public enum AccountStatus {
  ACTIVE("启用", "active"),
  DISABLED("停用", "disabled");

  private final String label;
  private final String apiName;

  AccountStatus(String label, String apiName) {
    this.label = label;
    this.apiName = apiName;
  }

  /** 返回中文名称。 */
  public String label() {
    return label;
  }

  /** HTTP 接口中使用的取值。 */
  public String apiName() {
    return apiName;
  }

  /**
   * 按 HTTP 接口中的取值查找。
   *
   * @param name 例如 active
   * @return 对应的状态；取值不合法时为空
   */
  public static Optional<AccountStatus> fromApiName(String name) {
    return Arrays.stream(values()).filter(s -> s.apiName.equals(name)).findFirst();
  }
}
