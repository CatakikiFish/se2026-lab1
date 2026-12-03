package com.campusmarket.model;

/**
 * 用户角色。普通用户同时具备买家与卖家身份，管理员只负责平台治理。
 */
public enum Role {
  USER("普通用户"),
  ADMIN("管理员");

  private final String label;

  Role(String label) {
    this.label = label;
  }

  /** 返回中文名称。 */
  public String label() {
    return label;
  }
}
