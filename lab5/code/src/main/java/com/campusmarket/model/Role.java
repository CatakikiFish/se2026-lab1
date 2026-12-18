package com.campusmarket.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * 用户角色。普通用户同时具备买家与卖家身份，管理员只负责平台治理。
 *
 * <p>实验五的公共接口中，二手交易项目的注册默认角色叫 buyer，业务管理员叫 admin，
 * 分别对应这里的 USER 和 ADMIN。
 */
public enum Role {
  USER("普通用户", "buyer"),
  ADMIN("管理员", "admin");

  private final String label;
  private final String apiName;

  Role(String label, String apiName) {
    this.label = label;
    this.apiName = apiName;
  }

  /** 返回中文名称。 */
  public String label() {
    return label;
  }

  /** HTTP 接口中使用的角色名。 */
  public String apiName() {
    return apiName;
  }

  /**
   * 按 HTTP 接口中的角色名查找。
   *
   * @param name 例如 buyer、admin
   * @return 对应的角色；本项目不支持该角色时为空
   */
  public static Optional<Role> fromApiName(String name) {
    return Arrays.stream(values()).filter(r -> r.apiName.equals(name)).findFirst();
  }
}
